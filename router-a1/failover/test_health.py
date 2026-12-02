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
        self.mem = self.w / "meminfo"
        self.mem.write_text("MemAvailable: 8192 kB\n")
        self.load = self.w / "loadavg"
        self.load.write_text("0.00 0.00 0.00 1/10 123\n")
        self.netdev = self.w / "netdev"
        self.netdev.write_text("eth0: 1000 1 0 0 0 0 0 0 2000 1 0 0 0 0 0 0\n")
        self.script = self.w / "health"
        self.script.write_text((ROUTER / "integration/a1-health").read_text()
            .replace("/usr/bin/curl", str(self.bin / "curl"))
            .replace("/etc_ro/ca-certificates.crt", str(self.ca))
            .replace("/proc/meminfo", str(self.mem))
            .replace("/proc/loadavg", str(self.load))
            .replace("/proc/net/dev", str(self.netdev)))
        self.command("curl", r'''#!/bin/sh
case " $* " in *" --version "*) printf "curl %s\n" "$CURL_VERSION"; exit 0;; esac
printf '%s\n' "$*" >> "$CALLS"
case " $* " in *" --write-out "*) [ "$TUNNEL" = yes ] || exit 1; printf "%s\n" "$METRICS"; exit 0;; esac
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
        self.command("sleep", r'''#!/bin/sh
if [ -n "$NET_AFTER" ]; then printf "%s\n" "$NET_AFTER" > "$NETDEV"; fi
''')
        self.env = dict(os.environ, PATH=str(self.bin)+":"+os.environ["PATH"],
                        CALLS=str(self.log), TUNNEL="yes", DIRECT="yes",
                        POLICY="yes", CLOCK="1760000000", CURL_VERSION="8.4.0",
                        METRICS="200 262144 1.000000 0.500000",
                        NETDEV=str(self.netdev), NET_AFTER="")

    def command(self, name, content):
        f = self.bin / name
        f.write_text(content)
        f.chmod(0o700)

    def check(self, **kwargs):
        result = subprocess.run(["sh", self.script, "check"], text=True,
            capture_output=True, timeout=10, env=dict(self.env, **kwargs), check=True)
        return result.stdout.strip()

    def test_padavan_shell_without_command_builtin(self):
        self.script.write_text(self.script.read_text().replace("set -eu\n", "set -eu\ncommand() { return 127; }\n", 1))
        self.assertEqual(self.check(), "healthy")
        self.assertEqual(self.speed(), "4194")

    def test_missing_curl_is_unknown(self):
        (self.bin / "curl").unlink()
        self.assertEqual(self.check(), "unknown")
        self.assertEqual(self.speed(), "unknown")
        self.assertFalse(self.log.exists())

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

    def speed(self, **kwargs):
        result = subprocess.run(["sh", self.script, "speed"], text=True,
            capture_output=True, timeout=10, env=dict(self.env, **kwargs), check=True)
        return result.stdout.strip()

    def test_speed_uses_body_duration_and_guarded_https(self):
        self.assertEqual(self.speed(), "4194")
        calls = self.log.read_text()
        self.assertIn("--interface 127.0.0.2", calls)
        self.assertIn("--max-filesize 262145", calls)
        self.assertIn("--max-time 6", calls)
        self.assertIn("--cacert", calls)
        self.assertNotIn("--insecure", calls)

    def test_speed_rejects_invalid_or_partial_response(self):
        for metrics in ("403 262144 1.0 0.5", "200 100 1.0 0.5",
                        "200 262144 0.5 0.5", "200 262144 nan 0.5",
                        "200 262144 1.0 0.999999", "200 262144 1.0 0.5 extra"):
            self.assertEqual(self.speed(METRICS=metrics), "unknown")
        self.assertEqual(self.speed(TUNNEL="no"), "unknown")

    def test_speed_skips_unbounded_curl_and_missing_policy(self):
        self.assertEqual(self.speed(CURL_VERSION="8.3.0"), "unknown")
        self.assertEqual(self.speed(POLICY="no"), "unknown")
        self.assertFalse(self.log.exists())

    def test_speed_skips_low_ram_and_busy_cpu(self):
        self.mem.write_text("MemAvailable: 2048 kB\n")
        self.assertEqual(self.speed(), "unknown")
        self.mem.write_text("MemAvailable: 8192 kB\n")
        self.load.write_text("2.00 1.00 1.00 3/10 123\n")
        self.assertEqual(self.speed(), "unknown")
        self.assertFalse(self.log.exists())

    def test_speed_skips_busy_link(self):
        self.assertEqual(self.speed(NET_AFTER="eth0: 100000 1 0 0 0 0 0 0 2000 1 0 0 0 0 0 0"), "unknown")
        self.assertFalse(self.log.exists())

    def test_speed_skips_missing_network_counters(self):
        self.netdev.write_text("lo: 1000 1 0 0 0 0 0 0 2000 1 0 0 0 0 0 0\n")
        self.assertEqual(self.speed(), "unknown")
        self.assertFalse(self.log.exists())

    def test_speed_skips_reset_network_counters(self):
        self.assertEqual(self.speed(NET_AFTER="eth0: 1 1 0 0 0 0 0 0 2 1 0 0 0 0 0 0"), "unknown")
        self.assertFalse(self.log.exists())

if __name__ == "__main__":
    unittest.main()
