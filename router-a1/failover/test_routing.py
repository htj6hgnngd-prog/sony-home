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
            udp_flag = w / "udp-experimental"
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
                ("/etc_ro/a1-reality/udp-experimental", udp_flag),
                ("/etc/storage/a1-reality", state),
                ("/var/run/a1-reality", runtime),
                ("/etc_ro/a1-reality/telegram-cidrs", ROUTER / "integration/telegram-cidrs"),
                ("/etc_ro/a1-reality/direct-domains", ROUTER / "integration/direct-domains"),
                ("/etc_ro/a1-reality/domains", ROUTER / "integration/domains"),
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
            self.assertIn("create a1_direct4 hash:ip family inet", rules)
            self.assertIn("create a1_direct6 hash:ip family inet6", rules)
            direct = "-A A1_REALITY -m set --match-set a1_direct4 dst -j RETURN"
            self.assertLess(rules.index(direct), rules.index("-A A1_REALITY -m set --match-set a1_reality4 dst -j DROP"))
            self.assertLess(rules.index("mangle -A A1_REALITY -m set --match-set a1_direct4 dst -j RETURN"),
                            rules.index("mangle -A A1_REALITY -p tcp -d 149.154.160.0/20"))
            self.assertIn("-A A1_REALITY -m set --match-set a1_direct6 dst -j RETURN", rules)
            self.assertIn("nat -A A1_REALITY_DNS -d 192.168.0.0/16 -j RETURN", rules)
            dns = subprocess.check_output(["sh", service, "dns-config"], env=env, text=True)
            self.assertIn("max-ttl=300", dns)
            self.assertIn("max-cache-ttl=300", dns)
            self.assertIn("ipset=/rutube.ru/a1_direct4,a1_direct6", dns)
            udp_mark = "-p udp -d 149.154.160.0/20 -j CONNMARK"
            self.assertNotIn(udp_mark, rules)
            udp_flag.touch()
            log.write_text("")
            subprocess.run(["sh", service, "policy"], env=env, check=True, timeout=5)
            rules = log.read_text()
            self.assertIn(udp_mark, rules)
            self.assertIn("-p udp --dport 19099 -j DROP", rules)
            self.assertIn("-p udp -m connmark --mark 0x20000000/0x20000000 -j TPROXY", rules)
            self.assertIn("-A A1_REALITY -d 149.154.160.0/20 -j DROP", rules)
            for port in (53, 443, 853):
                exception = f"-p udp --dport {port} -j RETURN"
                self.assertLess(rules.index(exception), rules.index(udp_mark))
            self.assertNotIn("-p udp -m set --match-set a1_reality4 dst -j CONNMARK", rules)



class LanReadiness(unittest.TestCase):
    """Run the actual service's readiness action with controlled kernel output."""
    RULE = "10960: from all fwmark 0x20000000/0x20000000 lookup 196"
    ROUTE = "local default dev lo scope host"
    CHECKS = (
        "iptables -t mangle -C PREROUTING -i br0 -j A1_REALITY",
        "iptables -t filter -C FORWARD -i br0 -j A1_REALITY",
        "ip6tables -t filter -C FORWARD -i br0 -j A1_REALITY",
        "iptables -t nat -C PREROUTING -i br0 -j A1_REALITY_DNS",
        "iptables -t nat -C A1_REALITY_DNS -p udp --dport 53 -j REDIRECT --to-ports 53",
        "iptables -t nat -C A1_REALITY_DNS -p tcp --dport 53 -j REDIRECT --to-ports 53",
        "iptables -t mangle -C A1_REALITY -m set --match-set a1_direct4 dst -j RETURN",
        "iptables -t mangle -C A1_REALITY -p tcp -m set --match-set a1_reality4 dst -j CONNMARK --set-xmark 0x20000000/0x20000000",
        "iptables -t mangle -C A1_REALITY -p tcp -m connmark --mark 0x20000000/0x20000000 -j TPROXY --on-port 19099 --tproxy-mark 0x20000000/0x20000000",
        "iptables -t filter -C A1_REALITY -m set --match-set a1_reality4 dst -j DROP",
        "ip6tables -t filter -C A1_REALITY -m set --match-set a1_reality6 dst -j DROP",
    )

    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        w = Path(temp.name)
        commands = w / "bin"
        commands.mkdir()
        self.service = w / "service"
        self.service.write_text((ROUTER / "integration/a1-reality").read_text()
            .replace("/var/run/a1-reality", str(w / "runtime"))
            .replace("/etc/storage/a1-reality", str(w / "storage")))
        ip = commands / "ip"
        ip.write_text('#!/bin/sh\ncase "$*" in\n'
                      '"-4 rule show") printf "%s\\n" "$RULE" ;;\n'
                      '"-4 route show table 196") printf "%s\\n" "$ROUTE" ;;\n'
                      '*) exit 2 ;;\nesac\n')
        ip.chmod(0o700)
        for name in ("iptables", "ip6tables"):
            cmd = commands / name
            cmd.write_text('#!/bin/sh\n[ "$MISSING" != "' + name + ' $*" ]\n')
            cmd.chmod(0o700)
        self.env = dict(os.environ, PATH=str(commands) + ":" + os.environ["PATH"],
                        RULE=self.RULE, ROUTE=self.ROUTE, MISSING="")

    def ready(self, **overrides):
        return subprocess.run(["sh", self.service, "policy-ready"],
            env=dict(self.env, **overrides), capture_output=True, timeout=5).returncode

    def test_complete_lan_policy_is_ready(self):
        self.assertEqual(self.ready(), 0)

    def test_each_missing_firewall_rule_is_not_ready(self):
        for rule in self.CHECKS:
            with self.subTest(rule=rule):
                self.assertNotEqual(self.ready(MISSING=rule), 0)

    def test_missing_or_conflicting_policy_route_is_not_ready(self):
        for rule in ("", "10960: from all lookup main",
                     self.RULE.replace("196", "197"),
                     self.RULE.replace("0x20000000", "0x10000000")):
            with self.subTest(rule=rule):
                self.assertNotEqual(self.ready(RULE=rule), 0)
        self.assertNotEqual(self.ready(ROUTE=""), 0)
        self.assertNotEqual(self.ready(ROUTE="default via 192.168.1.1 dev eth0"), 0)


if __name__ == "__main__":
    unittest.main()
