#!/usr/bin/env python3
"""Host regressions for the physical-device speech records and in-place install guard."""
from pathlib import Path
import runpy
import subprocess
import tempfile
import unittest
from types import SimpleNamespace
from unittest.mock import Mock, patch
from zipfile import ZipFile

SPEECH = runpy.run_path(str(Path(__file__).with_name("test-build55-speech.py")))
RELEASE = runpy.run_path(str(Path(__file__).with_name("test-build55-release.py")))
DEVICE = SPEECH["DEVICE"]


class SpeechTest(unittest.TestCase):
    def test_native_dispatch_requires_both_scalar_and_vector_support(self):
        # Build only the dispatch boundary. Stand-ins for the two Android headers
        # let us test missing feature combinations even on an FP16-capable phone.
        cpp = DEVICE["ROOT"] / "app/src/main/cpp"
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            (root / "asm").mkdir()
            (root / "sys").mkdir()
            (root / "asm/hwcap.h").write_text("#define HWCAP_FPHP 1UL\n#define HWCAP_ASIMDHP 2UL\n")
            (root / "sys/auxv.h").write_text("#define AT_HWCAP 16\nunsigned long getauxval(unsigned long);\n")
            binary = root / "dispatch"
            subprocess.run(["c++", "-std=c++17", "-I", root, "-I", cpp / "whisper-src/ggml/src/ggml-cpu",
                            cpp / "media/speech_cpu.cpp", Path(__file__).with_name("test-speech-cpu.cpp"),
                            "-o", binary], check=True)
            for flags in range(8):
                subprocess.run([binary, str(flags)], check=True)

    def test_exact_deadline_missing_control_or_duplicate_results_fail(self):
        raw = "queue,en,1999,1\nqueue,control,401,3\nOK (1 test)"
        parse = SPEECH["queue_results"]
        self.assertEqual(1999, parse(raw)["en"]["endpoint_to_drain_ms"])
        for bad in [raw.replace("1999", "2000"), raw.replace("1999", "0"), raw.replace("control", "en"),
                    raw.replace("401,3", "401,21"), raw.splitlines()[0], raw + "\n" + raw]:
            with self.assertRaises(ValueError):
                parse(bad)

    def test_timing_gate_uses_recording_duration_and_exact_packaged_bytes(self):
        folder = DEVICE["ROOT"] / "app/src/androidTest/assets/audio"
        keys = SPEECH["MEDIA"]["CASES"]["tiny"][1]
        with tempfile.TemporaryDirectory() as temp:
            apk = Path(temp) / "test.apk"
            with ZipFile(apk, "w") as file:
                for src in folder.iterdir():
                    file.write(src, "assets/audio/" + src.name)
            observations = {key: dict(elapsed_ms=1, decision="NO_CLEAR_WARNING"
                            if key == "control_wav" or "advice" in key else "DANGER") for key in keys}
            for key in keys:
                with self.assertRaisesRegex(ValueError, "decision"):
                    SPEECH["timings"]({**observations, key: dict(elapsed_ms=1, decision="UNABLE")}, apk)
            for time, fast in [(1393, True), (1394, False)]:
                observations["mr_demand_wav"]["elapsed_ms"] = time
                rows = SPEECH["timings"](observations, apk)
                self.assertEqual(fast, rows["mr_demand_wav"]["under_target"])
            observations["en_wav"]["elapsed_ms"] = 0
            with self.assertRaisesRegex(ValueError, "timing"):
                SPEECH["timings"](observations, apk)
            with ZipFile(apk, "w") as file:
                file.writestr("assets/audio/en-16.wav", b"truncated")
            with self.assertRaisesRegex(ValueError, "differs"):
                SPEECH["timings"](observations, apk)

    def test_runner_refuses_unrelated_installed_package_before_any_write(self):
        dev = DEVICE["Lab"](None)
        dev.installed = Mock(side_effect=["unexpected", None])
        dev.install = Mock()
        args = SimpleNamespace(fresh=False, upgrade_from=Path("old"))
        run = DEVICE["Lab"].run
        with patch.dict(DEVICE["PACKAGES"], inspect=Mock()), patch.dict(run.__globals__, digest=lambda _: "known"):
            with self.assertRaisesRegex(ValueError, "predecessor"):
                dev.run("standard", args)
        dev.install.assert_not_called()

    def test_release_refuses_a_foreign_preview_or_modified_predecessor(self):
        check = RELEASE["predecessor"]
        track = "connected"
        args = (Path("old"), track, RELEASE["BASE"] + ".connected", "local", Path("signed"))
        preview = "343156725bc739939b8bcd352d68f9109b1b852f9c4018509ef12711dd71a984"
        previous = "5461905ddac5de11b79bad28b283920415089288a23d28ede072de166a12695a"
        sign = Mock(return_value=Path("signed.apk"))
        for first, second, pin, expected in (
            ("changed", previous, "local", "preview"),
            (preview, previous, "other", "preview"),
            (preview, "changed", "local", "release"),
        ):
            with patch.dict(check.__globals__, digest=Mock(side_effect=[first, second]),
                            debug_signer=Mock(return_value=pin), sign_copy=sign):
                with self.assertRaisesRegex(ValueError, expected):
                    check(*args)
        sign.assert_called_once()
        with patch.dict(check.__globals__, digest=Mock(side_effect=[preview, previous]),
                        debug_signer=Mock(return_value="local"), sign_copy=sign):
            self.assertEqual(Path("signed.apk"), check(*args)[1])

    def test_release_requires_every_instrumentation_method(self):
        dev = Mock()
        dev.cold_help.return_value = {"p95_ms": 900}
        dev.instrument.return_value = "OK (14 tests)\nINSTRUMENTATION_CODE: -1"
        with self.assertRaisesRegex(ValueError, "Incomplete"):
            RELEASE["exercise"](dev, RELEASE["BASE"], "standard", None)
        dev.instrument.assert_called_once_with(RELEASE["BASE"], "-r")

    def test_release_trial_cleans_only_unchanged_fixtures_after_failure(self):
        # adb shell joins its command arguments. Exercise the resulting quoting
        # in a real shell with a disposable cache and no device connection.
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            source = root / "source"
            source.write_bytes(b"fixture")
            deployed = root / "cache/fixture"
            samples = [("tiny", DEVICE["digest"](source), "fixture")]
            run = subprocess.run

            def shell(prefix, package, *args, **kwargs):
                self.assertEqual(("run-as", "preview"), (prefix, package))
                return run(["sh", "-c", " ".join(args)], cwd=root, stdout=subprocess.PIPE,
                           **kwargs).stdout.decode().strip()

            def upload(command, **kwargs):
                self.assertEqual(["adb", "-d", "shell", "-T"], command[:4])
                shell(*command[4:], **kwargs)

            dev = SimpleNamespace(target=["-d"], shell=lambda *a: shell(*a, check=True))
            args = SimpleNamespace(tiny=source)
            with patch.dict(RELEASE["MEDIA"], SAMPLES=samples), patch.object(subprocess, "run", upload):
                with self.assertRaisesRegex(RuntimeError, "interrupted"):
                    with RELEASE["fixtures"](dev, "preview", args):
                        self.assertEqual(source.read_bytes(), deployed.read_bytes())
                        raise RuntimeError("interrupted")
                self.assertFalse(deployed.exists())
                with RELEASE["fixtures"](dev, "preview", args):
                    deployed.unlink()  # Android may reclaim cache space before cleanup.
                with self.assertRaisesRegex(ValueError, "changed test fixture"):
                    with RELEASE["fixtures"](dev, "preview", args):
                        deployed.write_bytes(b"changed")
                self.assertEqual(b"changed", deployed.read_bytes())


if __name__ == "__main__":
    unittest.main()
