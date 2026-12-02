"""Exercise the actual bounded profile store with synthetic records on the host."""
from pathlib import Path
import subprocess
import shutil
import tempfile


def main():
    directory = Path(__file__).resolve().parent
    with tempfile.TemporaryDirectory() as root:
        work = Path(root)
        state, runtime, domains = (work / name for name in ("storage", "run", "domains"))
        domains.write_text("youtube.com\n")
        dummy_client, save, dns = (work / name for name in ("client", "persist", "dns"))
        dummy_client.write_text('#!/bin/sh\n[ "$3" = 443 ]\n')
        save.write_text(f'#!/bin/sh\n[ ! -f "{work / "fail"}" ]\n')
        dns.write_text('#!/bin/sh\nexit 0\n')
        for fixture in (dummy_client, save, dns):
            fixture.chmod(0o700)
        seed = work / "personal.batch"
        service = work / "a1-reality"
        script = (directory / "a1-reality").read_text()
        for original, substitute in (
            ("/etc_ro/a1-reality/personal.batch", seed),
            ("/etc/storage/a1-reality", state), ("/var/run/a1-reality", runtime),
            ("/usr/sbin/lc-tunnel", dummy_client), ("/etc_ro/a1-reality/domains", domains),
            ("/etc_ro/a1-reality/direct-domains", directory / "direct-domains"),
            ("/sbin/mtd_storage.sh", save), ("/sbin/restart_dhcpd", dns),
        ):
            script = script.replace(original, str(substitute))
        service.write_text(script)
        service.chmod(0o700)

        def call(command, data="", code=0):
            proc = subprocess.run([service, command], input=data, text=True, capture_output=True, timeout=4)
            assert proc.returncode == code, (command, proc.returncode, proc.stderr)
            return proc.stdout

        fields = "server.example\n443\nsni.example\nAAAA\n\nnone\n1\n11111111-2222-4333-8444-555555555555\n"
        assert call("status").splitlines()[0] == "0 idle"
        call("request", "save 1\n" + fields)
        (state / "subscription").write_text("https://secret.example/private-subscription\n")
        diagnostic = call("diagnostics")
        assert "A1 VPN diagnostics" in diagnostic
        assert "11111111-2222" not in diagnostic
        assert "secret.example" not in diagnostic
        (state / "subscription").unlink()
        call("request", "save 2\n" + fields.replace("server.example", "other.example"))
        assert set(call("status").splitlines()[1:3]) == {"1", "2"}
        assert (state / "profile.1").stat().st_mode & 0o777 == 0o600
        assert (state / "profile.2").stat().st_mode & 0o777 == 0o600
        assert call("status").splitlines()[0] == "0 idle"
        call("request", "select 2\n")
        assert call("status").splitlines()[0] == "2 idle"
        call("request", "save 2\n" + fields.replace("443\n", "1\n"), code=2)
        assert (state / "profile.2").read_text().startswith("other.example")
        call("request", "select 4\n", code=2)
        (work / "fail").touch()
        call("request", "delete 2\n", code=1)
        assert call("status").startswith("2 idle\n1\n2\n")
        (work / "fail").unlink()
        call("request", "delete 2\n")
        assert call("status").startswith("0 idle\n1\n\n")
        call("request", "domains 0\nyoutu.be\nexample.net\n")
        assert call("dns-config").splitlines()[:4] == [
            "max-ttl=300", "max-cache-ttl=300",
            "ipset=/youtu.be/a1_reality4,a1_reality6", "ipset=/example.net/a1_reality4,a1_reality6",
        ]
        assert "ipset=/rutube.ru/a1_direct4,a1_direct6" in call("dns-config")
        for malformed in ("..example.net", "foo/.example", "-a.example", "a-.example", " one.test"):
            call("request", f"domains 0\n{malformed}\n", code=2)
        assert "youtube.com" not in call("status")
        assert "11111111" not in call("status")
        call("request", "select 1\n")
        call("request", "select 0\n")
        assert call("status").startswith("0 idle\n1\n\n")
        # V2: fifth profile is a first-class persistent slot, including rollback.
        for slot in (3, 4):
            call("request", f"save {slot}\n" + fields)
        (work / "fail").touch()
        call("request", "save 5\n" + fields, code=1)
        assert not (state / "profile.5").exists()
        (work / "fail").unlink()
        call("request", "save 5\n" + fields.replace("server.example", "fifth.example"))
        assert set(call("status").splitlines()[1:5]) == {"1", "3", "4", "5"}
        call("request", "select 5\n")
        assert call("status").startswith("5 idle\n")
        assert (state / "profile.5").stat().st_mode & 0o777 == 0o600
        (work / "fail").touch()
        call("request", "save 5\n" + fields, code=1)
        assert (state / "profile.5").read_text().startswith("fifth.example")
        call("request", "delete 5\n", code=1)
        assert call("status").startswith("5 idle\n")
        assert (state / "profile.5").exists()
        (work / "fail").unlink()
        call("request", "delete 5\n")
        assert call("status").startswith("0 idle\n")
        assert not (state / "profile.5").exists()
        call("request", "save 6\n" + fields, code=2)
        assert 'value="5"' in (directory / "web/A1_Reality.asp").read_text()
        # A multi-profile import is one transaction, not five independent saves.
        one = fields.replace("server.example", "one.example")
        two = fields.replace("server.example", "two.example")
        three = fields.replace("server.example", "three.example")
        batch = "batch 0\n3\n" + one + two + three
        call("request", batch)
        assert call("status").startswith("1 idle auto\n1\n2\n3\n")
        assert (state / "profile.3").read_text() == three
        call("request", "select 2\n")
        call("request", "batch 0\n3\n" + three + one + two)
        assert call("status").startswith("3 idle\n1\n2\n3\n")
        call("request", "batch 0\n2\n" + one + one, code=2)
        assert (state / "profile.3").read_text() == two
        call("request", "batch 0\n2\n" + one + two.replace("443\n", "1\n"), code=2)
        assert call("status").startswith("3 idle\n")
        (work / "fail").touch()
        call("request", "batch 0\n2\n" + one + three, code=1)
        assert (state / "profile.3").read_text() == two
        assert call("status").startswith("3 idle\n")
        (work / "fail").unlink()
        call("request", "batch 0\n2\n" + one + three)
        assert call("status").startswith("1 idle auto\n1\n2\n")
        assert not (state / "profile.3").exists()

        # Personal defaults are optional, validated and applied only on empty storage.
        shutil.rmtree(state)
        call("seed")
        assert not (state / "active").exists()
        seed.write_text("1\n" + one.replace("443\n", "1\n"))
        call("seed", code=2)
        assert not (state / "active").exists()
        seed.write_text("2\n" + one + two)
        (work / "fail").touch()
        call("seed", code=1)
        assert not (state / "active").exists()
        assert not (state / "profile.1").exists()
        (work / "fail").unlink()
        call("seed")
        assert call("status").startswith("1 idle auto\n1\n2\n")
        assert (state / "profile.1").stat().st_mode & 0o777 == 0o600
        call("request", "select 0\n")
        call("request", "delete 1\n")
        call("request", "delete 2\n")
        call("seed")
        assert call("status").startswith("0 idle\n\n")
        assert not (state / "profile.1").exists()
        shutil.rmtree(state)
        call("request", "save 1\n" + three)
        call("seed")
        assert (state / "profile.1").read_text() == three
        assert not (state / "profile.2").exists()
    print("Profile storage, rollback, private status, batch import and domain validation passed")


if __name__ == "__main__":
    main()
