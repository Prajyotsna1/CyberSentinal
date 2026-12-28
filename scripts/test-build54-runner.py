#!/usr/bin/env python3
"""Regression tests for the Build 54 hardware evidence collector."""
from pathlib import Path
import runpy
import unittest
from unittest.mock import Mock

DEVICE = runpy.run_path(str(Path(__file__).with_name("test-build54-device.py")))
MEDIA = runpy.run_path(str(Path(__file__).with_name("test-build54-media.py")))
Lab = DEVICE["Lab"]


class DeviceTest(unittest.TestCase):
    def test_reject_virtual_as_hardware(self):
        kind = DEVICE["device_kind"]
        self.assertEqual("physical", kind(None, "", "soc", "fixture"))
        self.assertEqual("emulator", kind("emulator-5554", "1", "ranchu", "sdk_gphone64_arm64"))
        for params in [(None, "1", "soc", "fixture"), (None, "", "ranchu", "fixture"),
                       (None, "", "soc", "sdk_gphone"), ("emulator-5554", "", "soc", "fixture"),
                       ("usb", "1", "ranchu", "fixture"), (None, "", "", "")]:
            with self.assertRaises(ValueError):
                kind(*params)

    def test_select_one_transport(self):
        self.assertEqual(["-d"], Lab(None).target)
        self.assertEqual(["-s", "emulator-5554"], Lab("emulator-5554").target)

    def test_preflight_identifies_firmware_without_collecting_device_ids(self):
        dev = Lab(None)
        info = {"ro.hardware": "soc", "ro.product.name": "phone", "ro.build.version.sdk": "36",
                "ro.product.cpu.abilist": "arm64-v8a", "sys.boot_completed": "1", "ro.product.model": "A",
                "ro.build.version.incremental": "test", "ro.build.version.security_patch": "2026-01-01",
                "ro.product.manufacturer": "OEM", "ro.kernel.qemu": ""}
        dev.shell = Mock(side_effect=lambda *a: info[a[1]] if a[0] == "getprop"
                         else "MemTotal: 4194304 kB" if a[0].startswith("head") else "0")
        result = dev.preflight(None)
        self.assertEqual(("physical", "OEM", "A", "test", 4096),
                         tuple(result[k] for k in ("kind", "manufacturer", "model", "firmware", "ram_mib")))

    def test_media_requires_exact_pack_and_fixture_ids(self):
        parse = MEDIA["observations"]
        for name, (version, ids) in MEDIA["CASES"].items():
            count, = [row[-1] for row in MEDIA["SAMPLES"] if row[0] == name]
            ok = f"OK ({count} test{'s' if count != 1 else ''})"
            rows = [f"{key},{version},DANGER,123" for key in sorted(ids)]
            raw = "\n".join(rows + [ok])
            self.assertEqual(ids, set(parse(name, raw, count)))
            for bad in (raw.replace(version, "0.0"), raw.replace(rows[0], "unknown," + rows[0].split(",", 1)[1]),
                        raw.replace(rows[0], ""), raw + "\n" + rows[0], raw + "\n" + ok, raw.replace(ok, "")):
                with self.assertRaises(ValueError):
                    parse(name, bad, count)

    def test_only_offline_previews_run_unfiltered(self):
        for track in ("standard", "connected", "lab"):
            args, expected = DEVICE["selection"](track)
            self.assertEqual([], args)
            self.assertEqual(DEVICE["CHECKS"]["suite"](track), expected)
        for track in ("guard", "pilot-device"):
            args, expected = DEVICE["selection"](track)
            self.assertEqual(["-e", "class"], args[:2])
            self.assertEqual({c + "#" + m for c, m in expected}, set(args[2].split(",")))
            self.assertIn(DEVICE["UPGRADE"], {c for c, _ in expected})
            self.assertNotRegex(args[2], "GuardIntegrationTest|LiveSpeechTest|requiredLocalPacks")
            cls, methods = DEVICE["FOCUSED"][track]
            source = "androidTestGuard" if track == "guard" else "pilotDeviceTest"
            path, = (DEVICE["ROOT"] / "app/src" / source).rglob(cls + ".kt")
            for method in methods:
                self.assertIn("@Test fun " + method + "(", path.read_text())

    def test_private_markers_are_rejected_and_never_echoed(self):
        scan = DEVICE["check_markers"]
        scan(b"ordinary log output")
        for m in DEVICE["MARKERS"]:
            for marker in [m, m.decode().encode("utf-16le")]:
                with self.assertRaises(ValueError) as error:
                    scan(b"x" + marker + b"y")
                self.assertNotIn(m.decode(), str(error.exception))

    def test_reject_missing_or_partial_scans(self):
        dev = Lab(None)
        dev.shell = Mock(return_value="package:example uid:10234")
        dev.adb = Mock(side_effect=[b"", b"TestRunner", b"partial"])
        for _ in range(2):
            with self.assertRaises(ValueError):
                dev.privacy("example")

    def test_reject_split_install_and_wrong_apk(self):
        dev = Lab(None)
        dev.shell = Mock(side_effect=["package:example", "package:/data/app/path/base.apk\npackage:split.apk"])
        with self.assertRaises(ValueError):
            dev.installed("example")
        dev.adb = Mock(return_value="Success")
        dev.installed = Mock(return_value="1" * 64)
        with self.assertRaises(ValueError):
            dev.install(Path(__file__), "example")

    def test_upgrade_requires_one_complete_result(self):
        expected = {("Fixture", "roundtrip")}
        event = ("INSTRUMENTATION_STATUS: class=Fixture\nINSTRUMENTATION_STATUS: test=roundtrip\n"
                 "INSTRUMENTATION_STATUS: numtests=1\nINSTRUMENTATION_STATUS: current=1\n"
                 "INSTRUMENTATION_STATUS_CODE: ")
        raw = event + "1\n" + event + "0\nOK (1 test)\nINSTRUMENTATION_CODE: -1"
        result = DEVICE["run_result"]
        self.assertEqual({"Fixture": 1}, result(raw, expected))
        for bad in [raw.replace("CODE: 0", "CODE: -3"), raw + "\n" + raw, "OK (1 test)", "private"]:
            with self.assertRaises(ValueError) as error:
                result(bad, expected)
            self.assertNotIn("private", str(error.exception))

    def test_help_rejects_warm_launch(self):
        dev = Lab(None)
        dev.shell = Mock(return_value="Status: ok\nLaunchState: WARM\nTotalTime: 100")
        with self.assertRaises(ValueError):
            dev.cold_help("example", 1)
        dev.shell = Mock(side_effect=[f"Status: ok\nLaunchState: COLD\nTotalTime: {i}" for i in range(20, 0, -1)])
        self.assertEqual({"count": 20, "p95_ms": 19, "max_ms": 20}, dev.cold_help("example", 20))


if __name__ == "__main__":
    unittest.main()
