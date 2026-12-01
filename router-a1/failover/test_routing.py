"""Verify the actual A1 policy generator with recording firewall stubs.
This is a host test, not a Linux 3.4 forwarding or physical-router test.
"""
import os
from pathlib import Path
import subprocess
import tempfile
import unittest

ROUTER = Path(__file__).resolve().parents[1]
# A known IPv4 and IPv6 Telegram endpoint, with no DNS classification.
class DirectIPPolicy(unittest.TestCase):
    def test_telegram_without_dns(self):
        with tempfile.TemporaryDirectory() as root:
            w = Path(root)
            state, runtime, commands = (w / x for x in ("storage", "run", "bin"))
            for d in (state, runtime, commands):
                d.mkdir()
            (state / "active").write_text("1\n")
            (state / "profile.1").write_text("synthetic\n")
            log = w / "rules"
            stub = commands / "stub"
            stub.write_text("""#!/bin/sh
name=${0##*/}
printf '%s %s\\n' "$name" "$*" >> "$RULE_LOG"
case "$name" in
    *restore) cat >> "$RULE_LOG" ;;
    iptables|ip6tables)
        case " $* " in *" -C "*|*" -D "*) exit 1 ;; esac ;;
esac
exit 0
""")
            stub.chmod(0o700)
            for name in ("iptables", "ip6tables", "iptables-restore",
                         "ip6tables-restore", "ipset", "ip"):
                (commands / name).symlink_to(stub)
            script = (ROUTER / "integration/a1-reality").read_text()
            for old, new in (
                ("/etc/storage/a1-reality", state),
                ("/var/run/a1-reality", runtime),
                ("/etc_ro/a1-reality/telegram-cidrs", ROUTER / "integration/telegram-cidrs"),
                ("/usr/sbin/a1-health", ROUTER / "integration/a1-health"),
            ):
                script = script.replace(old, str(new))
            service = w / "service"
            service.write_text(script)
            env = dict(os.environ, PATH=str(commands) + ":" + os.environ["PATH"], RULE_LOG=str(log))
            subprocess.run(["sh", service, "policy"], env=env, check=True, timeout=5)
            rules = log.read_text()
            self.assertIn("-p tcp -d 149.154.160.0/20 -j CONNMARK", rules)
            self.assertIn("-A A1_REALITY -d 149.154.160.0/20 -j DROP", rules)
            self.assertIn("-A A1_REALITY -d 2001:b28:f23d::/48 -j DROP", rules)
            self.assertLess(rules.index("-d 192.168.0.0/16 -j RETURN"),
                            rules.index("-p tcp -d 149.154.160.0/20 -j CONNMARK"))
            self.assertIn("-j TPROXY --on-port 19099", rules)
            self.assertNotIn("-p udp -j DROP", rules)

if __name__ == "__main__":
    unittest.main()
