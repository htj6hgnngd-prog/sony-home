"""Exercise subscription lifecycle against the actual profile store."""
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parent

class Worker(unittest.TestCase):
    def test_import_update_failure_and_unchanged_no_flash_write(self):
        with tempfile.TemporaryDirectory() as root:
            w = Path(root)
            state, runtime = w / "storage", w / "run"
            client, persist, helper = w / "client", w / "persist", w / "helper"
            client.write_text("#!/bin/sh\n[ \"$3\" = 443 ]\n")
            persist.write_text(f'#!/bin/sh\n[ ! -f "{w / "fail-save"}" ] || exit 1\nprintf x >> "{w / "writes"}"\n')
            helper.write_text(f'''#!/bin/sh
case "$1" in
  validate-url) grep -q '^https://' ;;
  fetch) cat >/dev/null; [ ! -f "{w / "fail-fetch"}" ] && cat "{w / "batch"}" ;;
  parse) [ ! -f "{w / "fail-parse"}" ] && cat ;;
  *) exit 2 ;;
esac
''')
            for p in (client, persist, helper): p.chmod(0o700)
            source = (ROOT / "a1-reality").read_text()
            for old, new in (("/etc/storage/a1-reality", state),
                ("/var/run/a1-reality", runtime), ("/usr/sbin/lc-tunnel", client),
                ("/sbin/mtd_storage.sh", persist), ("/usr/sbin/a1-subscription", helper),
                ("/etc_ro/a1-reality/domains", ROOT / "domains"),
                ("/etc_ro/a1-reality/direct-domains", ROOT / "direct-domains")):
                source = source.replace(old, str(new))
            service = w / "service"
            service.write_text(source)
            service.chmod(0o700)
            def call(*args, data="", code=0):
                p = subprocess.run([service, *args], input=data, text=True, capture_output=True, timeout=8)
                self.assertEqual(p.returncode, code, p.stderr)
                return p.stdout
            fields = "server.example\n443\nsni.example\nAAAA\n\nnone\n1\n11111111-2222-4333-8444-555555555555\n"
            a = fields.replace("server.example", "one.example")
            b = fields.replace("server.example", "two.example")
            c = fields.replace("server.example", "three.example")
            (w / "batch").write_text("batch 0\n2\n" + a + b)
            url = "https://sub.example/?token=synthetic"
            call("request", data="subscribe 0\n" + url + "\n")
            self.assertFalse((state / "subscription").exists())
            call("subscription-worker")
            self.assertEqual((state / "subscription").read_text().strip(), url)
            self.assertTrue(call("status").startswith("1 idle auto\n1\n2\n"))
            self.assertNotIn(url, call("status"))
            writes = (w / "writes").read_text()
            call("request", data="subscription-refresh 0\n")
            call("subscription-worker")
            self.assertEqual((w / "writes").read_text(), writes)
            (w / "fail-fetch").touch()
            call("request", data="subscribe 0\nhttps://other.example/?token=synthetic\n")
            call("subscription-worker")
            self.assertEqual((state / "subscription").read_text().strip(), url)
            self.assertEqual((state / "profile.1").read_text(), a)
            (w / "fail-fetch").unlink()
            (w / "batch").write_text("batch 0\n2\n" + b + c)
            (w / "fail-save").touch()
            call("request", data="subscription-refresh 0\n")
            call("subscription-worker")
            self.assertEqual((state / "profile.1").read_text(), a)
            self.assertEqual((state / "subscription").read_text().strip(), url)
            (w / "fail-save").unlink()
            call("request", data="subscription-refresh 0\n")
            call("subscription-worker")
            self.assertEqual((state / "profile.1").read_text(), b)
            self.assertEqual((state / "subscription").read_text().strip(), "https://other.example/?token=synthetic")
            # Returning updated slots must not undo an explicit VPN shutdown.
            call("request", data="select 0\n")
            (w / "batch").write_text("batch 0\n2\n" + c + a)
            call("request", data="subscription-refresh 0\n")
            call("subscription-worker")
            self.assertEqual((state / "profile.1").read_text(), c)
            self.assertEqual(call("status").splitlines()[:3], ["0 idle", "1", "2"])
            call("request", data="subscription-clear 0\n")
            self.assertFalse((state / "subscription").exists())
            self.assertTrue((state / "profile.1").exists())

if __name__ == "__main__":
    unittest.main()
