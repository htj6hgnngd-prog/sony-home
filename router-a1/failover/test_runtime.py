"""Run the real service/decision core on a host with synthetic profile files."""
from pathlib import Path
import subprocess
import tempfile
import unittest

ROUTER = Path(__file__).resolve().parents[1]

class RuntimeFailover(unittest.TestCase):
    def test_auto_selection_is_runtime_only_and_manual_wins(self):
        with tempfile.TemporaryDirectory() as root:
            w = Path(root)
            state, runtime = w / "storage", w / "runtime"
            state.mkdir()
            persist = w / "persist"
            persist.write_text("#!/bin/sh\nexit 0\n")
            persist.chmod(0o700)
            for i in (1, 2, 5):
                (state / f"profile.{i}").write_text(f"synthetic {i}\n")
            script = (ROUTER / "integration/a1-reality").read_text()
            for old, new in (
                ("/etc/storage/a1-reality", state),
                ("/var/run/a1-reality", runtime),
                ("/sbin/mtd_storage.sh", persist),
                ("/usr/sbin/a1-failover", ROUTER / "failover/decision.sh"),
                ("/etc_ro/a1-reality/domains", ROUTER / "integration/domains"),
                ("/etc_ro/a1-reality/direct-domains", ROUTER / "integration/direct-domains"),
            ):
                script = script.replace(old, str(new))
            service = w / "service"
            service.write_text(script)
            def call(*args, data="", code=0):
                p = subprocess.run(["sh", service, *map(str, args)], input=data,
                                   text=True, capture_output=True, timeout=5)
                self.assertEqual(p.returncode, code, p.stderr)
                return p.stdout
            call("request", data="auto 1\n")
            generation = (runtime / "generation").read_text().strip()
            self.assertTrue(call("status").startswith("1 idle auto\n"))
            call("sample", 1, generation, 100, "down")
            self.assertTrue(call("status").startswith("1 idle auto\n"))
            call("sample", 1, generation, 115, "unknown")
            call("sample", 1, generation, 130, "down")
            self.assertTrue(call("status").startswith("1 idle auto\n"))
            call("sample", 1, generation, 145, "down")
            self.assertTrue(call("status").startswith("2 idle auto\n"))
            self.assertEqual((state / "active").read_text(), "1\n")
            call("request", data="select 5\n")
            self.assertTrue(call("status").startswith("5 idle\n"))
            # A stale health result must not override an explicit manual change.
            call("sample", 2, generation, 160, "down")
            call("sample", 2, generation, 175, "down")
            self.assertTrue(call("status").startswith("5 idle\n"))
            self.assertEqual((state / "active").read_text(), "5\n")
            call("request", data="auto 5\n")
            new = (runtime / "generation").read_text().strip()
            self.assertNotEqual(generation, new)
            call("sample", 5, new, 190, "down")
            call("sample", 5, new, 205, "down")
            self.assertTrue(call("status").startswith("1 idle auto\n"))
            self.assertEqual((state / "active").read_text(), "5\n")
            call("request", data="select 0\n")
            self.assertTrue(call("status").startswith("0 idle\n"))

            # Real speed samples must reach the decision core, but never flash.
            call("request", data="auto 1\n")
            speed_gen = (runtime / "generation").read_text().strip()
            call("sample", 1, speed_gen, 300, "speed", 0)
            call("sample", 1, speed_gen, 310, "speed", "oops", code=2)
            call("sample", 1, speed_gen, 320, "speed", 100001, code=2)
            call("sample", 1, speed_gen, 330, "speed", "04000", code=2)
            for t in (400, 700):
                call("sample", 1, speed_gen, t, "speed", 4000)
                self.assertTrue(call("status").startswith("1 idle auto\n"))
            call("sample", 1, speed_gen, 1000, "speed", 4000)
            self.assertTrue(call("status").startswith("2 idle auto\n"))
            self.assertEqual((state / "active").read_text(), "1\n")
            call("sample", 1, speed_gen, 1010, "speed", 100)
            self.assertTrue(call("status").startswith("2 idle auto\n"))
            call("sample", 2, speed_gen, 1020, "speed", 3000)
            self.assertTrue(call("status").startswith("1 idle auto\n"))
            call("request", data="select 5\n")
            for t in (1100, 1400, 1700):
                call("sample", 1, speed_gen, t, "speed", 100)
            self.assertTrue(call("status").startswith("5 idle\n"))
            self.assertEqual((state / "active").read_text(), "5\n")

            # Elective speed checks need auto mode and at least two profiles.
            call("speed-due", code=1)
            call("request", data="auto 5\n")
            call("speed-due")
            (state / "profile.1").unlink()
            (state / "profile.2").unlink()
            call("speed-due", code=1)
            call("request", data="select 0\n")
            call("speed-due", code=1)

if __name__ == "__main__":
    unittest.main()
