"""Exercise the local HTTPS bootstrap with synthetic NVRAM and storage."""
from pathlib import Path
import os
import subprocess
import tempfile
import unittest

SOURCE = Path(__file__).with_name("a1-https-init")


class HTTPSBootstrap(unittest.TestCase):
    def test_create_preserve_and_update_ip_san(self):
        with tempfile.TemporaryDirectory() as root:
            work = Path(root)
            storage = work / "https"
            commands = work / "bin"
            commands.mkdir()
            (work / "ip").write_text("192.168.1.1\n")
            (work / "proto").write_text("0\n")
            nvram = commands / "nvram"
            nvram.write_text(f'''#!/bin/sh
case "$1:$2" in
  get:lan_ipaddr) cat "{work / 'ip'}" ;;
  get:http_proto) cat "{work / 'proto'}" ;;
  set:http_proto=2) printf '2\\n' > "{work / 'proto'}" ;;
  commit:) printf x >> "{work / 'commits'}" ;;
  *) exit 2 ;;
esac
''')
            nvram.chmod(0o700)
            save = work / "save"
            save.write_text(f'#!/bin/sh\nprintf x >> "{work / "saves"}"\n')
            save.chmod(0o700)
            script = work / "a1-https-init"
            script.write_text(SOURCE.read_text().replace("/etc/storage/https", str(storage))
                              .replace("/var/run/a1-https-init.lock", str(work / "lock"))
                              .replace("/var/run/a1-cert.XXXXXX", str(work / "a1-cert.XXXXXX"))
                              .replace("/sbin/mtd_storage.sh", str(save))
                              .replace("/sbin/restart_httpd", str(work / "restart")))
            script.chmod(0o700)
            (work / "restart").write_text(f'#!/bin/sh\nprintf x >> "{work / "restarts"}"\n')
            (work / "restart").chmod(0o700)
            env = os.environ | {"PATH": str(commands) + ":" + os.environ["PATH"]}

            def run(mode="boot"):
                return subprocess.run([script, mode], env=env, capture_output=True, timeout=20)

            self.assertEqual(run().returncode, 0)
            cert = storage / "server.crt"
            key = storage / "server.key"
            self.assertTrue(cert.is_symlink() and key.is_symlink())
            self.assertEqual((work / "proto").read_text(), "2\n")
            self.assertIn("IP Address:192.168.1.1", subprocess.check_output(
                ["openssl", "x509", "-in", cert, "-noout", "-text"], text=True))
            first = (storage / "a1-cert.pem").read_bytes()
            self.assertEqual(run().returncode, 0)
            self.assertEqual(first, (storage / "a1-cert.pem").read_bytes())
            self.assertEqual((work / "saves").read_text(), "x")
            (work / "ip").write_text("192.168.1.2\n")
            self.assertEqual(run("refresh").returncode, 0)
            self.assertIn("IP Address:192.168.1.2", subprocess.check_output(
                ["openssl", "x509", "-in", cert, "-noout", "-text"], text=True))
            self.assertNotEqual(first, (storage / "a1-cert.pem").read_bytes())
            self.assertEqual((work / "restarts").read_text(), "x")
            custom = (storage / "a1-cert.pem").read_bytes()
            cert.unlink()
            key.unlink()
            cert.write_bytes(custom)
            key.write_bytes(custom)
            (work / "ip").write_text("192.168.1.3\n")
            self.assertEqual(run().returncode, 0)
            self.assertNotEqual(cert.read_bytes(), custom)
            self.assertEqual(key.read_bytes(), custom)
            self.assertIn("IP Address:192.168.1.3", subprocess.check_output(
                ["openssl", "x509", "-in", cert, "-noout", "-text"], text=True))
            subprocess.run(["openssl", "req", "-x509", "-new", "-key", key,
                            "-sha256", "-days", "1", "-subj", "/CN=192.168.1.3",
                            "-addext", "subjectAltName=IP:192.168.1.3",
                            "-addext", "basicConstraints=CA:FALSE", "-out", cert],
                           check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
            self.assertEqual(run().returncode, 0)
            subprocess.run(["openssl", "x509", "-in", cert, "-noout", "-checkend", "604800"],
                           check=True, stdout=subprocess.DEVNULL)
            self.assertEqual(key.read_bytes(), custom)
            key.write_text("invalid private key\n")
            self.assertNotEqual(run().returncode, 0)
            cert.unlink()
            key.unlink()
            (storage / "a1-cert.pem").unlink()
            (work / "proto").write_text("0\n")
            date = commands / "date"
            date.write_text("#!/bin/sh\necho 0\n")
            date.chmod(0o700)
            self.assertEqual(run().returncode, 0)
            self.assertFalse(cert.exists())
            self.assertEqual((work / "proto").read_text(), "0\n")


if __name__ == "__main__":
    unittest.main()
