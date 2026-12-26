#!/usr/bin/env python3
"""Host-only regression tests for the M4 Android 16 emulator modem link."""
import io
import os
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch

from phone_emulator import LIMIT, ModemLink, main


class ModemLinkTest(unittest.TestCase):
    def setUp(self):
        self.sent = []
        self.received = bytearray()
        self.acknowledged = []
        self.link = ModemLink(self.sent.append, self.received.extend, self.acknowledged.append)

    def test_switch_ack_cannot_satisfy_queued_list_query(self):
        self.link.request(b"AT+CHLD=2\rAT+CLCC\r")
        self.assertEqual([b"AT+CHLD=2\r"], self.sent)
        self.link.response(b"OK\r")
        self.assertEqual(["switch"], self.acknowledged)
        self.assertEqual(b"", self.received)
        self.assertEqual([b"AT+CHLD=2\r", b"AT+CLCC\r"], self.sent)
        held = b"+CLCC: 1,1,1,0,0\rOK\r"
        self.link.response(held)
        self.assertEqual(held, self.received)

    def test_answer_and_unsolicited_events_survive_arbitrary_fragmentation(self):
        for byte in b"ATA\rAT+CLCC\r":
            self.link.request(bytes([byte]))
        for byte in b"RING\rOK\r+CLCC: 1,1,0,0,0\rOK\r":
            self.link.response(bytes([byte]))
        self.assertEqual([b"ATA\r", b"AT+CLCC\r"], self.sent)
        self.assertEqual(["answer"], self.acknowledged)
        self.assertEqual(b"RING\r+CLCC: 1,1,0,0,0\rOK\r", self.received)

    def test_genuine_empty_after_answer_switch_or_release_is_forwarded(self):
        for command in (b"ATA", b"AT+CHLD=2", b"AT+CHLD=11", b"AT+CHLD=0", b"ATH"):
            with self.subTest(command=command):
                self.received.clear()
                self.link.request(command + b"\rAT+CLCC\r")
                self.link.response(b"OK\r")
                self.link.response(b"OK\r")
                self.assertEqual(b"OK\r", self.received)

    def test_failed_control_cannot_hide_a_disconnect(self):
        for error in (b"ERROR", b"+CME ERROR: 22", b"+CMS ERROR: 1"):
            self.link.request(b"AT+CHLD=2\rAT+CLCC\r")
            self.link.response(error + b"\rNO CARRIER\r")
            self.link.response(b"OK\r")
            self.assertEqual(error + b"\rNO CARRIER\rOK\r", self.received)
            self.received.clear()
        self.assertFalse(self.acknowledged)

    def test_unrelated_commands_keep_their_own_replies(self):
        self.link.request(b"AT+CMUT=0\rATA\rAT+CLCC\r")
        self.link.response(b"OK\r")
        self.link.response(b"OK\r")
        self.link.response(b"+CLCC: 1,1,1,0,0\r+CLCC: 2,1,0,0,0\rOK\r")
        self.assertEqual(b"OK\r+CLCC: 1,1,1,0,0\r+CLCC: 2,1,0,0,0\rOK\r", self.received)
        self.assertEqual(["answer"], self.acknowledged)

    def test_prompt_and_payload(self):
        self.link.request(b"AT+CMGS=1\r00\x1a\r")
        self.link.response(b"> \r")
        self.assertEqual(b"00\x1a\r", self.sent[-1])
        self.link.response(b"+CMGS: 2\rOK\r")
        self.assertEqual(b"> \r+CMGS: 2\rOK\r", self.received)

    def test_missing_ack_fails_without_inventing_a_call_list(self):
        with patch("phone_emulator.time.monotonic", side_effect=[0, 6]):
            self.link.request(b"ATA\rAT+CLCC\r")
            self.link.response(b"RING\r")
            with self.assertRaises(RuntimeError):
                self.link.check_timeout()
        self.assertEqual([b"ATA\r"], self.sent)
        self.assertEqual(b"RING\r", self.received)

    def test_unterminated_frames_are_bounded(self):
        for feed in (self.link.request, self.link.response):
            with self.assertRaises(RuntimeError):
                feed(b"x" * (LIMIT + 1))


class LauncherTest(unittest.TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.home = Path(temp.name)
        (self.home / "M47_test.ini").write_text(f"path={self.home}\n")
        self.enterContext(patch.dict(os.environ, ANDROID_HOME=temp.name, ANDROID_AVD_HOME=temp.name))
        self.enterContext(patch("sys.argv", ["phone_emulator.py", "M47_test", "--port", "5580"]))
        self.direct = self.enterContext(patch("phone_emulator.os.execv", side_effect=SystemExit(0)))
        self.relay = self.enterContext(patch("phone_emulator.launch"))

    def configure(self, api, build):
        image = f"system-images/android-{api}/default/arm64-v8a"
        (self.home / "config.ini").write_text(f"image.sysdir.1={image}/\n")
        directory = self.home / image
        directory.mkdir(parents=True)
        (directory / "build.prop").write_text(f"ro.build.id={build}\n")

    def test_android_15_bypasses_the_link(self):
        self.configure(35, "AE3A.240806.019")
        with self.assertRaises(SystemExit) as exit_status:
            main()
        self.assertEqual(0, exit_status.exception.code)
        self.direct.assert_called_once()
        self.relay.assert_not_called()

    def test_android_16_uses_link_with_either_renderer(self):
        self.configure(36, "BE2A.250530.026.D1")
        for gpu in ("host", "swiftshader"):
            with self.subTest(gpu=gpu), patch("phone_emulator.signal.signal"), \
                    patch("sys.argv", ["phone_emulator.py", "M47_test", "--port", "5580", "--gpu", gpu]):
                self.relay.reset_mock()
                main()
                self.relay.assert_called_once()
                command = self.relay.call_args.args[0]
                self.assertEqual(gpu, command[command.index("-gpu") + 1])
        self.direct.assert_not_called()

    def test_other_android_16_builds_are_rejected(self):
        self.configure(36, "BE2A.250530.026.D10")
        with patch("sys.stderr", new=io.StringIO()), self.assertRaises(SystemExit) as exit_status:
            main()
        self.assertEqual(2, exit_status.exception.code)
        self.direct.assert_not_called()
        self.relay.assert_not_called()


if __name__ == "__main__":
    unittest.main()
