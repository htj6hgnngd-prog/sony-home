"""Check the real probe classifier with deterministic command boundaries."""
from pathlib import Path
import os
import subprocess
import tempfile
import unittest

ROUTER = Path(__file__).resolve().parents[1]

class Health(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.w = Path(self.temp.name)
        self.bin = self.w / "bin"
        self.bin.mkdir()
        self.log = self.w / "calls"
        self.ca = self.w / "ca"
        self.ca.touch()
        self.script = self.w / "health"
        self.script.write_text((ROUTER / "integration/a1-health").read_text()
            .replace("/etc_ro/ca-certificates.crt", str(self.ca)))
        self.command("curl", r'''#!/bin/sh
printf '%s\n' "$*" >> "$CALLS"
case " $* " in
  *" --interface 127.0.0.2 "*) [ "$TUNNEL" = yes ] ;;
  *) [ "$DIRECT" = yes ] ;;
esac
''')
        self.command("ip", r'''#!/bin/sh
[ "$POLICY" = yes ] || exit 1
case "$*" in
  "-4 rule show") printf '10961: from 127.0.0.2 lookup 196\n' ;;
  "-4 route show table 196") printf 'local default dev lo scope host\n' ;;
esac
''')
        self.command("iptables", '#!/bin/sh\n[ "$POLICY" = yes ]\n')
        self.command("date", '#!/bin/sh\nprintf "%s\\n" "$CLOCK"\n')
        self.env = dict(os.environ, PATH=str(self.bin)+":"+os.environ["PATH"],
                        CALLS=str(self.log), TUNNEL="yes", DIRECT="yes",
                        POLICY="yes", CLOCK="1760000000")

    def command(self, name, content):
        f = self.bin / name
        f.write_text(content)
        f.chmod(0o700)

    def check(self, **kwargs):
        result = subprocess.run(["sh", self.script, "check"], text=True,
            capture_output=True, timeout=10, env=dict(self.env, **kwargs), check=True)
        return result.stdout.strip()

    def test_tunnel_health_uses_pinned_source_and_authenticated_tls(self):
        self.assertEqual(self.check(), "healthy")
        calls = self.log.read_text()
        self.assertIn("--interface 127.0.0.2", calls)
        self.assertIn("--cacert", calls)
        self.assertNotIn("--insecure", calls)
        self.assertNotIn(" -k ", calls)
        self.assertIn("--max-time", calls)

    def test_confirmed_failure_requires_working_direct_https(self):
        self.assertEqual(self.check(TUNNEL="no"), "down")
        calls = self.log.read_text().splitlines()
        self.assertGreaterEqual(sum("--interface 127.0.0.2" in c for c in calls), 2)
        self.assertTrue(any("--interface" not in c for c in calls))

    def test_wan_or_dns_failure_is_unknown(self):
        self.assertEqual(self.check(TUNNEL="no", DIRECT="no"), "unknown")

    def test_bad_clock_is_not_a_server_failure(self):
        self.assertEqual(self.check(CLOCK="1000"), "unknown")
        self.assertFalse(self.log.exists())

    def test_missing_policy_is_not_a_server_failure(self):
        self.assertEqual(self.check(POLICY="no"), "policy_error")
        self.assertFalse(self.log.exists())

if __name__ == "__main__":
    unittest.main()
