"""Real Linux transparent TCP path test; execute only in a fresh net namespace.
It verifies the health routing, not the REALITY client, remote provider or A1 kernel.
"""
from pathlib import Path
import os
import socket
import ssl
import subprocess
import tempfile
import threading

HEALTH = Path(__file__).resolve().parents[1] / "integration/a1-health"
def run(*args, **kwargs):
    return subprocess.run(args, check=True, timeout=15, **kwargs)

def main():
    if os.geteuid() != 0:
        raise RuntimeError("run in an isolated root network namespace")
    # Refuse to modify any namespace containing a non-loopback interface.
    if {name for _, name in socket.if_nameindex()} != {"lo"}:
        raise RuntimeError("not a fresh isolated network namespace")
    run("ip", "link", "set", "lo", "up")
    run("sh", str(HEALTH), "prepare")
    run("sh", str(HEALTH), "ready")
    with tempfile.TemporaryDirectory() as work:
        cert, key = [str(Path(work) / x) for x in ("cert.pem", "key.pem")]
        run("openssl", "req", "-x509", "-newkey", "rsa:2048", "-nodes",
            "-days", "1", "-subj", "/CN=probe.invalid",
            "-addext", "subjectAltName=DNS:probe.invalid",
            "-keyout", key, "-out", cert, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
        ctx.load_cert_chain(cert, key)
        listener = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
        listener.setsockopt(socket.SOL_IP, 19, 1)  # IP_TRANSPARENT
        listener.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        listener.bind(("0.0.0.0", 19099))
        listener.listen(2)
        listener.settimeout(8)
        seen = []
        errors = []
        def serve():
            try:
                for index in range(2):
                    raw, peer = listener.accept()
                    seen.append((raw.getsockname(), peer))
                    try:
                        with ctx.wrap_socket(raw, server_side=True) as tls:
                            tls.settimeout(3)
                            request = tls.recv(4096)
                            if not request:
                                if index == 0: raise RuntimeError('missing authenticated HTTP request')
                                continue
                            tls.sendall(b"HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n")
                    except (ssl.SSLError, BrokenPipeError, ConnectionResetError):
                        raw.close()
                        if index == 0: raise  # only the second request must reject the hostname
            except Exception as exc:
                errors.append(repr(exc))
        worker = threading.Thread(target=serve, daemon=True)
        worker.start()
        base = ["curl", "--disable", "--noproxy", "*", "--ipv4", "--interface", "127.0.0.2",
                "--cacert", cert, "--silent", "--head", "--connect-timeout", "3", "--max-time", "5"]
        result = subprocess.run(base + ["--show-error", "--resolve", "probe.invalid:443:198.51.100.10",
                     "https://probe.invalid/"], capture_output=True, text=True, timeout=8)
        assert result.returncode == 0, (result.stderr, seen, errors)
        assert "403 Forbidden" in result.stdout, result.stdout
        bad = subprocess.run(base + ["--resolve", "wrong.invalid:443:198.51.100.10",
                                    "https://wrong.invalid/"], timeout=8, capture_output=True)
        assert bad.returncode == 60, bad.returncode
        worker.join(timeout=8)
        listener.close()
        assert not errors, errors
        assert not worker.is_alive()
        assert len(seen) == 2, seen
        assert all(dst == ("198.51.100.10", 443) and peer[0] == "127.0.0.2"
                   for dst, peer in seen), seen
        # The listener is gone: a direct path may never satisfy the same check.
        failed = subprocess.run(base + ["--resolve", "probe.invalid:443:198.51.100.10",
                                        "https://probe.invalid/"], timeout=8, capture_output=True)
        assert failed.returncode != 0
    run("sh", str(HEALTH), "clear")
    assert subprocess.run(["sh", str(HEALTH), "ready"]).returncode != 0
    print("Real kernel transparent route, certificate hostname rejection and no-listener failure passed")

if __name__ == "__main__":
    main()
