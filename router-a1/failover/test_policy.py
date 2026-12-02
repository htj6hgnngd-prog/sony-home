"""Host regression tests for the actual POSIX shell failover decision core."""
import subprocess
from pathlib import Path
import tempfile
import unittest

POLICY=Path(__file__).with_name("decision.sh")

class TestPolicy(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory()
        self.state=Path(self.temp.name)/"state"
    def tearDown(self):
        self.temp.cleanup()
    def sample(self, now, active, status, rate=0, slots="1 2 3 4 5", target=8000):
        p=subprocess.run(["sh",str(POLICY),str(self.state),str(now),str(active),slots,status,str(rate),str(target)],capture_output=True,text=True,check=True)
        return p.stdout.strip()
    def test_disconnect_requires_two_consecutive_failures(self):
        self.assertEqual(self.sample(100,1,"down"),"keep 1")
        self.assertEqual(self.sample(115,1,"down"),"switch 2")
    def test_health_resets_failure_streak(self):
        self.sample(100,1,"down")
        self.sample(115,1,"healthy")
        self.assertEqual(self.sample(130,1,"down"),"keep 1")
    def test_unknown_does_not_trigger_switch(self):
        self.sample(100,1,"down")
        self.sample(115,1,"unknown")
        self.assertEqual(self.sample(130,1,"down"),"keep 1")
    def test_three_speed_samples_and_hold(self):
        self.assertEqual(self.sample(100,1,"speed",4000),"keep 1")
        self.assertEqual(self.sample(400,1,"speed",4000),"keep 1")
        self.assertEqual(self.sample(700,1,"speed",4000),"switch 2")
        self.assertEqual(self.sample(710,2,"speed",6000),"keep 2")
        for t in (720,730,740):
            self.assertEqual(self.sample(t,2,"speed",3000),"keep 2")
    def test_slow_trial_reverts_if_no_improvement(self):
        for t in (100,400,700): self.sample(t,1,"speed",4000)
        self.assertEqual(self.sample(740,2,"speed",3000),"switch 1")
        self.assertEqual(self.sample(750,1,"speed",4000),"keep 1")
    def test_slow_trial_accepts_measurable_improvement(self):
        for t in (100,400,700): self.sample(t,1,"speed",4000)
        self.assertEqual(self.sample(740,2,"speed",6000),"keep 2")
    def test_five_slots_and_bounded_cycle(self):
        for t,a,b in ((100,1,2),(130,2,3),(160,3,4),(190,4,5)):
            self.sample(t,a,"down")
            self.assertEqual(self.sample(t+15,a,"down"),f"switch {b}")
        self.sample(220,5,"down")
        self.assertEqual(self.sample(235,5,"down"),"keep 5")
        self.assertEqual(self.sample(500,5,"down"),"switch 1")
    def test_single_slot_no_switch(self):
        self.sample(100,1,"down",slots="1")
        self.assertEqual(self.sample(115,1,"down",slots="1"),"keep 1")
    def test_disabled_no_switch(self):
        self.assertEqual(self.sample(100,0,"down"),"keep 0")
    def test_explicit_reset_after_manual_selection(self):
        self.sample(100,1,"down")
        self.assertEqual(self.sample(115,3,"down"),"keep 3")
        self.assertEqual(self.sample(130,3,"down"),"switch 4")
    def test_backwards_clock_reset(self):
        self.sample(1000,1,"down")
        self.assertEqual(self.sample(10,1,"down"),"keep 1")
    def test_removed_trial_origin_never_selected(self):
        for t in (100,400,700): self.sample(t,1,"speed",4000)
        self.assertEqual(self.sample(740,2,"speed",3000,slots="2 3 4 5"),"keep 2")

    def test_zero_rate_is_not_a_slow_measurement(self):
        for t in (100,400,700):
            self.assertEqual(self.sample(t,1,"speed",0),"keep 1")
    def test_expired_unknown_trial_cannot_revert_on_stale_baseline(self):
        for t in (100,400,700): self.sample(t,1,"speed",4000)
        self.assertEqual(self.sample(1000,2,"unknown"),"keep 2")
        self.assertEqual(self.sample(1015,2,"speed",3000),"keep 2")
    def test_failed_speed_trial_restores_last_working_slot(self):
        for t in (100,400,700): self.sample(t,1,"speed",4000)
        self.assertEqual(self.sample(710,2,"down"),"keep 2")
        self.assertEqual(self.sample(725,2,"down"),"switch 1")
        self.sample(740,1,"down")
        self.assertEqual(self.sample(755,1,"down"),"switch 3")

    def test_failed_speed_trial_falls_back_when_origin_is_removed(self):
        for t in (100,400,700): self.sample(t,1,"speed",4000)
        self.assertEqual(self.sample(710,2,"down",slots="2 3"),"keep 2")
        self.assertEqual(self.sample(725,2,"down",slots="2 3"),"switch 3")

if __name__=="__main__":
    unittest.main()
