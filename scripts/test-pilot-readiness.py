"""Check the paired emulator preflight without ADB or live calls."""
import runpy
import unittest
from pathlib import Path
from unittest.mock import Mock, patch


runner = runpy.run_path(str(Path(__file__).with_name("test-pilot-pair.py")))
wait_for_pair = runner["wait_for_pair"]
FIRST = "cpu  50 0 50 100 0 0 0 0 0 0\n"
IDLE = FIRST + "cpu  100 0 100 200 0 0 0 0 0 0\n"
BUSY = FIRST + "cpu  101 0 100 199 0 0 0 0 0 0\n"
HOST = "3: wlan0 inet 10.0.2.16/24 scope global wlan0"
GUEST = "3: wlan0 inet 10.0.2.17/24 scope global wlan0"


class PairReadinessTest(unittest.TestCase):
    def check_pair(self, replies):
        pool = Mock(map=map)
        clock = Mock()
        clock.monotonic.side_effect = [0, 1, 31]
        run = Mock(side_effect=replies)
        with patch.dict(wait_for_pair.__globals__, run=run, time=clock):
            wait_for_pair(["host", "guest"], pool)
        return run.call_args_list

    def test_each_guest_must_reach_the_other(self):
        calls = self.check_pair([HOST, GUEST, IDLE, IDLE])
        self.assertIn("10.0.2.17", calls[2].args[-1])
        self.assertIn("10.0.2.16", calls[3].args[-1])

    def test_missing_duplicate_or_disjoint_wifi_cannot_start_a_call(self):
        for guest in ("", HOST, GUEST.replace("10.0.2.", "10.0.3.")):
            with self.subTest(guest=guest), self.assertRaises(RuntimeError):
                self.check_pair([HOST, guest])

    def test_unreachable_busy_or_stalled_peer_cannot_start_a_call(self):
        for bad in (FIRST, BUSY, FIRST + FIRST):
            for a, b in [(bad, IDLE), (IDLE, bad)]:
                with self.subTest(a=a, b=b), self.assertRaises(RuntimeError):
                    self.check_pair([HOST, GUEST, a, b])

    def test_local_audio_runs_on_each_guest_and_requires_both_tests(self):
        run = Mock(side_effect=["OK (2 tests)", "OK (1 test)"])
        with patch.dict(runner["check_local_audio"].__globals__, run=run, print=Mock()):
            with self.assertRaisesRegex(SystemExit, "guest"):
                runner["check_local_audio"](["host", "guest"])
        self.assertEqual(["host", "guest"], [call.args[0] for call in run.call_args_list])
        for call in run.call_args_list:
            self.assertIn(runner["LOCAL_AUDIO"], call.args)

    def test_failed_local_audio_stops_before_the_second_guest(self):
        run = Mock(return_value="FAILURES!!!")
        with patch.dict(runner["check_local_audio"].__globals__, run=run, print=Mock()):
            with self.assertRaisesRegex(SystemExit, "host"):
                runner["check_local_audio"](["host", "guest"])
        run.assert_called_once()


if __name__ == "__main__":
    unittest.main()
