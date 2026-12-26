#!/usr/bin/env python3
"""Host regression tests for the M7 Android test reports and disposable guest checks."""
import json
from pathlib import Path
import runpy
import unittest
from unittest.mock import Mock
from xml.etree import ElementTree as ET

SCRIPTS = Path(__file__).resolve().parent
CHECK = runpy.run_path(str(SCRIPTS / "check-emulator-tests.py"))
RELEASE = runpy.run_path(str(SCRIPTS / "test-release-emulator.py"))
EVIDENCE = SCRIPTS.parent / "docs/evidence"


def events(number, method, status):
    return (f"INSTRUMENTATION_STATUS: current={number}\nINSTRUMENTATION_STATUS: numtests=2\n"
            f"INSTRUMENTATION_STATUS: class=Example\nINSTRUMENTATION_STATUS: test={method}\n"
            f"INSTRUMENTATION_STATUS_CODE: {status}\n")


def simulated(delays, off=False):
    rows = ["trial,fixture,expected,actual,bound_to_decision_ms"]
    for index, delay in enumerate(delays):
        case = ["blocked", "allowed", "unlisted"][index % 3]
        decision = "Reject" if case == "blocked" and not off else "Allow"
        rows.append(f"{index+1},{case},{decision},{decision},{delay}")
    return "\n".join(rows)


class ReportsTest(unittest.TestCase):
    expected = {("Example", "first"), ("Example", "second")}
    good = (events(1, "first", 1) + events(1, "first", 0) +
            events(2, "second", 1) + events(2, "second", 0) +
            "OK (2 tests)\nINSTRUMENTATION_CODE: -1\n")

    def test_full_run_requires_each_test_once(self):
        self.assertEqual(CHECK["results"](self.good, self.expected), {"Example": 2})
        for raw in (self.good.replace("second", "first"), self.good.replace("second", "unknown"),
                    self.good.replace(events(1, "first", 1), ""), self.good + self.good,
                    self.good.replace("numtests=2", "numtests=1"), self.good.split("OK")[0]):
            with self.assertRaises(ValueError):
                CHECK["results"](raw, self.expected)

    def test_skip_error_and_process_death_fail_even_with_success_footer(self):
        for status in (-1, -2, -3, -4):
            raw = self.good.replace(events(1, "first", 0), events(1, "first", status))
            with self.assertRaises(ValueError):
                CHECK["results"](raw, self.expected)
        for raw in (self.good.replace("OK (2 tests)", "Process crashed"), self.good + "interrupted"):
            with self.assertRaises(ValueError):
                CHECK["results"](raw, self.expected)

    def test_common_and_variant_tests_are_included(self):
        for track, extra in (("standard", "FileCohortTest"), ("connected", "ScreeningTest"),
                             ("lab", "ExerciseFlowTest")):
            names = {c.split(".")[-1] for c, _ in CHECK["suite"](track)}
            self.assertTrue({extra, "PreviewPrivacyTest", "ScreenshotFlowTest", "HelpNowTest", "FileCohortTest"}
                            <= names)

    def test_replacement_requires_different_payload_and_same_package_without_downgrade(self):
        validate = RELEASE["APK"]["validate_replacement"]
        old = {"package": RELEASE["APP"], "version_code": 44, "sha256": {"unsigned.apk": "a" * 64}}
        new = dict(old, sha256={"unsigned.apk": "b" * 64})
        validate(old, new)
        validate(old, dict(new, version_code=45))
        for bad in (old, dict(new, package=RELEASE["APP"] + ".connected"), dict(new, version_code=43)):
            with self.assertRaises(ValueError):
                validate(old, bad)

    def test_nearest_rank_and_deadline(self):
        valid = RELEASE["validate_calls"](simulated([499] * 48 + [1500, 1999]), 50, False)
        self.assertEqual(valid, dict(callbacks=50, allow=33, reject=17, p95_ms=499, max_ms=1999))
        for times in ([499] * 47 + [500] * 3, [10] * 49 + [2000], [10] * 49, [-1] * 50):
            with self.assertRaises(ValueError):
                RELEASE["validate_calls"](simulated(times), 50, False)

    def test_cannot_substitute_disarmed_results_or_hide_wrong_fixture(self):
        passed = simulated([10] * 3, True)
        self.assertEqual(RELEASE["validate_calls"](passed, 3, True)["allow"], 3)
        for data in (passed, simulated([10] * 3).replace("allowed", "blocked"),
                     simulated([10] * 3).replace("Reject,Reject", "Reject,Allow")):
            with self.assertRaises(ValueError):
                RELEASE["validate_calls"](data, 3, False)

    def test_reject_physical_and_non_test_guests(self):
        guest = RELEASE["Guest"]
        with self.assertRaises(ValueError):
            guest("usb-device", RELEASE["APP"])
        device = guest("emulator-5554", RELEASE["APP"])
        device.adb = Mock(side_effect=["1", "36", "1", "Personal\nOK"])
        with self.assertRaisesRegex(ValueError, "disposable"):
            device.preflight()
        device.adb = Mock(side_effect=["1", "36", "1", "M7_36\nOK", "existing package"])
        with self.assertRaisesRegex(ValueError, "empty"):
            device.preflight()

    def test_switch_state_comes_from_the_control_with_the_named_child(self):
        tree = ET.fromstring("""
            <hierarchy>
              <node package="app" checkable="true" checked="false" content-desc="Other" />
              <node package="app" checkable="true" checked="true">
                <node package="app" checkable="false" checked="false" content-desc="Reject blocked numbers" />
              </node>
            </hierarchy>
        """)
        control = RELEASE["control"]
        for state in ("true", "false"):
            tree[1].set("checked", state)
            self.assertEqual(control(tree, "app", "Reject blocked numbers", "switch").get("checked"), state)
        self.assertIsNone(control(tree, "other", "Reject blocked numbers", "switch"))
        self.assertIsNone(control(tree, "app", "Unknown", "switch"))


class PublishedPreviewTest(unittest.TestCase):
    """Check the aggregate records without the private packets, Git history or an SDK."""

    def test_review_and_replacement_refer_to_the_recorded_build(self):
        policy = RELEASE["APK"]["POLICY"]
        for track in ("standard", "connected"):
            old = json.loads((EVIDENCE / f"m7-integrity-{track}/build.json").read_bytes())
            first = None
            for run in ("m7-closeout", "m7-verification"):
                folder = EVIDENCE / run / track
                build = json.loads((folder / "build.json").read_bytes())
                review = json.loads((folder / "review.json").read_bytes())
                trial = json.loads((folder / "emulator.json").read_bytes())
                self.assertEqual(build["track"], track)
                self.assertIs(build["modified_inputs"], False)
                self.assertIs(build["reproduced"], True)
                self.assertEqual(review["build_sha256"], policy["digest"](folder / "build.json"))
                self.assertEqual(review["scope"]["package"], build["package"])
                self.assertEqual(review["decision"], "Hold")
                self.assertIsNone(review["release_apk_sha256"])
                self.assertIsNone(review["signer_sha256"])
                self.assertTrue(all(value is None for value in review["evidence_sha256"].values()))
                self.assertEqual(review["matrix"], {lang: dict.fromkeys(policy["TIERS"], "Hold")
                                                   for lang in policy["LANGUAGES"]})
                self.assertEqual((trial["kind"], trial["api"], trial["signing"]), ("emulator", 36, "disposable"))
                self.assertEqual((trial["package"], trial["revision"]), (build["package"], build["revision"]))
                self.assertEqual(trial["unsigned_sha256"], build["sha256"]["unsigned.apk"])
                self.assertCountEqual(trial["offline_help"], policy["LANGUAGES"])
                self.assertEqual(trial["replacement"]["previous_unsigned_sha256"], old["sha256"]["unsigned.apk"])
                self.assertEqual(trial["replacement"]["preserved_help_language"], "mr")
                RELEASE["APK"]["validate_replacement"](old, build)
                if first is not None:
                    for name in ("unsigned.apk", "unsigned.aab"):
                        self.assertEqual(build["sha256"][name], first["sha256"][name])
                first = build

    def test_each_published_screening_summary_matches_its_own_trials(self):
        for run in ("m7-closeout", "m7-verification"):
            folder = EVIDENCE / run / "connected"
            summary = json.loads((folder / "emulator.json").read_bytes())["screening"]
            self.assertIs(summary["offline_help_after_disable"], True)
            for filename, key, n in (("screening", "active", 50), ("disarmed", "after_role_regrant", 3),
                                     ("disabled", "after_user_disable", 3)):
                rows = (folder / f"{filename}.csv").read_text()
                self.assertEqual(RELEASE["validate_calls"](rows, n, key != "active"), summary[key])


if __name__ == "__main__":
    unittest.main()
