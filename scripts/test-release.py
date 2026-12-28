#!/usr/bin/env python3
"""Synthetic checks for M7. Never use these fixtures as release evidence."""
import contextlib
import csv
from functools import partial
import hashlib
import io
import itertools
import json
from pathlib import Path
import runpy
import subprocess
import tarfile
import tempfile
import unittest
import xml.etree.ElementTree as ET
from unittest.mock import patch
from zipfile import ZipFile

POLICY = runpy.run_path(str(Path(__file__).with_name("check-release.py")))
BUILD = runpy.run_path(str(Path(__file__).with_name("prepare-release.py")))
ADVANCE = runpy.run_path(str(Path(__file__).with_name("advance-release.py")))
DELIVERY = runpy.run_path(str(Path(__file__).with_name("release-delivery.py")))
APK = "a" * 64
PIN = "b" * 64


class SourceTest(unittest.TestCase):
    source = BUILD["SOURCE"]

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        home = Path(tmp.name)
        self.repo, self.work, self.output = home / "repo", home / "work", home / "packet"
        self.gradle = self.repo / "app/build.gradle.kts"
        self.gradle.parent.mkdir(parents=True)
        self.work.mkdir()
        self.gradle.write_text("plugins { }\n")
        self.git("init", "-q")
        self.commit()

    def git(self, *args):
        return subprocess.check_output(["git", "-c", "user.name=Fixture", "-c", "user.email=test@example.invalid",
                                        "-c", "commit.gpgsign=false", *args], cwd=self.repo)

    def commit(self):
        self.git("add", "app")
        self.git("commit", "-qm", "synthetic fixture")

    def snapshot(self, strict=True):
        return self.source["snapshot"](self.repo, self.work, self.output, strict)

    def test_clean_sources_verify_by_revision_even_after_head_moves(self):
        facts = self.snapshot()
        self.assertFalse(facts["modified_inputs"])
        self.gradle.write_text("plugins { /* new version */ }")
        self.commit()
        self.source["verify"](self.repo, self.output, facts["revision"])
        with self.assertRaisesRegex(ValueError, "input list"):
            self.source["verify"](self.repo, self.output, self.git("rev-parse", "HEAD").decode().strip())

    def test_correct_working_copy_cannot_mask_corrupt_git_blob(self):
        self.gradle.write_bytes(b"\0" * 13496)
        self.commit()
        self.gradle.write_text("plugins { }\n")
        with self.assertRaisesRegex(ValueError, "app/build.gradle.kts"):
            self.snapshot(False)
        self.assertFalse(self.output.exists())

    def test_working_input_damage_blocks_preview_too(self):
        for data in (b"", b"\0" * 128, b"plugins {\0}"):
            self.gradle.write_bytes(data)
            with self.assertRaisesRegex(ValueError, "NUL-corrupted"):
                self.snapshot(False)

    def test_repo_scan_recognizes_the_five_non_android_failures_together(self):
        names = ("CyberSentinel-2.0-PRD.pdf", "SETUP_AND_TESTING_GUIDE.md",
                 "backend/firestore.rules", "backend/test/contract.test.js", "backend/test/emulator.test.js")
        for name in names:
            path = self.repo / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(b"\0" * 512)
        self.git("add", "--", *names)
        with self.assertRaises(ValueError) as caught:
            self.source["scan"](self.repo, None)
        for name in names:
            self.assertIn(name, str(caught.exception))
        self.commit()
        for name in names:
            (self.repo / name).write_bytes(b"%PDF-1.7\n\0\n%%EOF" if name.endswith(".pdf") else b"text")
        self.git("add", "--", *names)
        self.assertEqual(len(self.source["scan"](self.repo, None)), 6)
        with self.assertRaisesRegex(ValueError, "firestore.rules"):
            self.snapshot()
        self.assertFalse(self.output.exists())
        self.commit()
        self.snapshot()
        self.assertNotIn(b"backend/firestore.rules", (self.output / "inputs.sha256").read_bytes())

    def test_partial_nul_text_and_truncated_pdf_rejected_but_binary_data_allowed(self):
        for name, data in (("b.rules", b"rule\0"), ("b.js", b"\0test"), ("c.pdf", b"%PDF-1.7")):
            with self.subTest(name=name), self.assertRaises(ValueError):
                self.source["fingerprint"](name, data, False)
        self.source["fingerprint"]("audio.wav", b"RIFF\0\0", False)

    def test_index_flags_and_untracked_inputs_cannot_hide_drift(self):
        self.git("update-index", "--assume-unchanged", "app/build.gradle.kts")
        self.gradle.write_text("plugins { /* changed */ }")
        with self.assertRaisesRegex(ValueError, "differ"):
            self.snapshot()
        self.gradle.write_text("plugins { }\n")
        extra = self.repo / "app/src/main/extra.kt"
        extra.parent.mkdir(parents=True)
        extra.write_text("class Extra")
        with self.assertRaisesRegex(ValueError, "differ"):
            self.snapshot()
        self.assertTrue(self.snapshot(False)["modified_inputs"])

    def test_staged_edits_count_even_after_restoring_only_the_working_file(self):
        self.gradle.write_text("plugins { /* staged */ }")
        self.git("add", "app/build.gradle.kts")
        self.gradle.write_text("plugins { }\n")
        with self.assertRaisesRegex(ValueError, "differ"):
            self.snapshot()
        self.assertTrue(self.snapshot(False)["modified_inputs"])

    def test_repacked_source_with_modified_bytes_or_links_fails(self):
        revision = self.snapshot()["revision"]
        for kind in ("modified", "symlink", "duplicate", "absent", "executable"):
            with tarfile.open(self.output / "source.tar.gz", "w:gz") as archive:
                item = tarfile.TarInfo("app/build.gradle.kts")
                data = self.gradle.read_bytes()
                if kind == "symlink":
                    item.type, item.linkname = tarfile.SYMTYPE, "../outside"
                if kind == "modified":
                    data = data.upper()
                if kind == "executable":
                    item.mode = 0o755
                item.size = len(data)
                for _ in range({"absent": 0, "duplicate": 2}.get(kind, 1)):
                    archive.addfile(item, io.BytesIO(data))
            with self.subTest(kind=kind), self.assertRaises(ValueError):
                self.source["verify"](self.repo, self.output, revision)


def matrix(connected):
    yield POLICY["DEVICE_FIELDS"] + (POLICY["CALL_FIELDS"] if connected else [])
    for n, (lang, tier) in enumerate(itertools.product(POLICY["LANGUAGES"], POLICY["TIERS"])):
        api = (31, 33, 34, 35, 36)[n % 5]
        yield [APK, "physical", f"vendor{n % 3}", f"fixture{n}", "firmware", str(api), tier, lang,
               str(int(n == 0)), str(int(api == 36)), "pass", "pass"] + (
               ["test", "50", "0", "0", "499", "pass", "54", "50", "10", "10", "10", "10", "5", "5",
                "pass", "pass", "pass", "pass"] if connected else [])


def qualification(facts, apk):
    reports = POLICY["written_reports"](facts["track"])
    data = POLICY["QUALIFICATION"]["template"](facts, reports)
    data.update(apk_sha256=apk, reports_passed=dict.fromkeys(reports, True))
    hits = dict(scams=50, scam_danger=45, genuine=50, genuine_danger=1)
    for lang in POLICY["LANGUAGES"]:
        data["fluent_reviewers"][lang] = ["fixture-a", "fixture-b"]
        data["text"][lang].update(hits)
    for row in data["upi"].values():
        row.update(trials=30, correct=30, external_actions=0)
    for files in data["unedited_files"].values():
        for name, row in files.items():
            row.update(hits)
            if "/speech/" in name:
                row.update(unseen_speakers=20, action_polarity_correct=95, protective=30, protective_auto_eligible=0,
                           amount_errors=3, p95_latency_ms=799, p95_duration_ms=1000)
    for row in data["speed"].values():
        row.update(cold_help_p95_ms=2000, text_p95_ms=500, memory_p95_mib=512, battery_and_thermal_reported=True)
    data["pilot"].update(participants=dict.fromkeys(POLICY["LANGUAGES"], 8), older=8, new_upi=6, talkback=1,
                         generic_first=16, generic_verified=45, guided_verified=52, generic_completed=64,
                         guided_completed=61, help_unaided_20s=28)
    return data


class ReviewTest(unittest.TestCase):
    def setUp(self):
        # SourceTest uses a real local repository. These tests use tiny stand-in build files.
        self.enterContext(patch.dict(POLICY["SOURCE"], {"verify": lambda *_: None, "scan": lambda *_: None}))
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.folder = Path(tmp.name) / "packet"
        self.trust = Path(tmp.name) / "trust"
        self.trust.mkdir()
        (self.trust / "stopped-apks.json").write_text("{}")
        (self.folder / "evidence").mkdir(parents=True)
        for name in POLICY["FILES"]:
            (self.folder / name).write_text(name)
        self.facts = {"package": POLICY["APP"], "track": "standard", "version_name": "2.0",
                      "revision": "c" * 40, "modified_inputs": False, "reproduced": True, "version_code": 100,
                      "min_sdk": 31, "target_sdk": 36, "assets_sha256": {"scam_model.json": APK},
                      "release_jvm_passed": 151, "release_lint_issues": 0, "apk_zipalign_kb": 16,
                      "elf_load_alignment": {"fixture.so": 16384},
                      "sha256": {n: POLICY["digest"](self.folder / n) for n in POLICY["FILES"]}}
        build = self.folder / "build.json"
        build.write_text(json.dumps(self.facts))
        self.review = POLICY["draft"](self.facts, POLICY["digest"](build))

    def complete(self, track="standard", stage=1):
        self.facts.update(track=track, package=POLICY["PACKAGES"][track])
        build = self.folder / "build.json"
        build.write_text(json.dumps(self.facts))
        self.review["build_sha256"] = POLICY["digest"](build)
        self.review.update(decision="Go", stage_percent=stage, release_apk_sha256=APK,
                           signer_sha256=PIN, rollback_owner="ops", scope=POLICY["scope"](track))
        for lang in self.review["matrix"]:
            self.review["matrix"][lang] = dict.fromkeys(POLICY["TIERS"], "Go")
        for gate in POLICY["gates"](track, stage):
            path = POLICY["evidence_path"](self.folder, gate)
            if gate == "devices":
                with path.open("w", newline="") as out:
                    csv.writer(out).writerows(matrix(track == "connected"))
            elif gate.startswith("approval-"):
                prior = int(gate.split("-")[1])
                path.parent.mkdir(parents=True, exist_ok=True)
                data = dict(self.review, stage_percent=prior,
                            evidence_sha256=POLICY["evidence_hashes"](self.folder, track, prior))
                path.write_text(json.dumps(data))
            elif gate == "rollback" or gate.startswith("stage-"):
                self.operations(track, gate)
            elif gate == "qualification":
                path.write_text(json.dumps(qualification(self.facts, APK)))
            else:
                path.write_text(f"Synthetic {gate}\n{self.facts['package']}\n{self.review['release_apk_sha256']}\n")
        self.review["evidence_sha256"] = POLICY["evidence_hashes"](self.folder, track, stage)

    def operations(self, track, gate):
        path = POLICY["evidence_path"](self.folder, gate)
        report = path.with_suffix(".md")
        report.write_text("Synthetic " + gate)
        record = POLICY["operations_template"](track, gate)
        record.update(apk_sha256=self.review["release_apk_sha256"], report_sha256=POLICY["digest"](report),
                      date="2024-12-01" if gate == "rollback" else self.review["date"])
        if gate == "rollback":
            record.update(owner="ops", witness="qa", checks=dict.fromkeys(record["checks"], True))
        else:
            approval = POLICY["evidence_path"](self.folder, gate.replace("stage-", "approval-"))
            if gate == f"stage-{self.review['stage_percent']}":
                approval = self.folder / "review.json"
            record.update(approval_sha256=POLICY["digest"](approval), observed_installations=5,
                          incidents=dict.fromkeys(record["incidents"], 0))
        path.write_text(json.dumps(record))

    def edit_record(self, gate, change):
        path = POLICY["evidence_path"](self.folder, gate)
        record = json.loads(path.read_bytes())
        change(record)
        path.write_text(json.dumps(record))
        self.review["evidence_sha256"][gate] = POLICY["digest"](path)

    def blockers(self):
        return POLICY["blockers"](self.folder, self.review, self.facts)

    def save(self):
        (self.folder / "review.json").write_text(json.dumps(self.review))

    def check(self, trust=None, monitor=False):
        self.save()
        with contextlib.redirect_stdout(io.StringIO()):
            return POLICY["check"](self.folder, trust, monitor=monitor)

    def test_binding_requires_a_fresh_reproduced_draft_with_expected_payload(self):
        self.enterContext(patch.dict(DELIVERY["POLICY"]["SOURCE"], {"verify": lambda *_: None}))
        deliver = DELIVERY["bind"]
        output = self.folder.parent / "signed"
        signed = self.folder.parent / "external.apk"
        signed.write_bytes(b"signed")
        self.save()
        pin = self.trust / "apk-cert.sha256"
        pin.write_text(PIN)
        expected = self.facts["sha256"]["unsigned.apk"]
        with patch.dict(DELIVERY["POLICY"], {"check_apk": unittest.mock.Mock(),
                                             "verify_models": unittest.mock.Mock()}):
            with self.assertRaisesRegex(ValueError, "Unexpected unsigned"):
                deliver(self.folder, output, self.trust, APK, signed)
            for field, value in [("modified_inputs", True), ("reproduced", False), ("version_name", "preview")]:
                with patch.dict(self.facts, {field: value}):
                    path = self.folder / "build.json"
                    path.write_text(json.dumps(self.facts))
                    self.review["build_sha256"] = POLICY["digest"](path)
                    self.save()
                    with self.assertRaisesRegex(ValueError, "reproducible"):
                        deliver(self.folder, output, self.trust, expected, signed)
            path.write_text(json.dumps(self.facts))
            self.review["build_sha256"] = POLICY["digest"](path)
            self.save()
            stops = self.trust / "stopped-apks.json"
            for key in (expected, POLICY["digest"](signed)):
                stops.write_text(json.dumps({key: "operator_hold"}))
                with self.assertRaisesRegex(ValueError, "stopped"):
                    deliver(self.folder, output, self.trust, expected, signed)
                self.assertFalse(output.exists())
            stops.write_text("{}")
            deliver(self.folder, output, self.trust, expected, signed)
            self.assertFalse((self.folder / "release.apk").exists())
            result = json.loads((output / "review.json").read_bytes())
            self.assertEqual(result["decision"], "Hold")
            self.assertEqual(result["signer_sha256"], PIN)
            self.assertEqual(result["release_apk_sha256"], POLICY["digest"](signed))
            self.assertEqual(json.loads((output / "templates/qualification.json").read_bytes())["apk_sha256"],
                             result["release_apk_sha256"])
            with self.assertRaises(ValueError):
                deliver(self.folder, output, self.trust, expected, signed)

    def test_delivery_refuses_wrong_stage_late_stop_changed_apk_and_outside_cohort(self):
        self.complete()
        output = self.folder.parent / "stage"
        stage = DELIVERY["stage"]
        payload = self.folder / "release.apk"
        payload.write_bytes(b"synthetic")
        sha = POLICY["digest"](payload)
        self.review["release_apk_sha256"] = sha
        self.save()
        cohort = DELIVERY["cohort"]
        tokens = [f"{i:032x}" for i in range(2000)]
        buckets = [cohort(POLICY["APP"], sha, t) for t in tokens]
        self.assertEqual(set(buckets), set(range(100)))
        inside, outside = (tokens[buckets.index(i)] for i in [0, 1])
        for bad in ("", "123", "z" * 32, "a" * 33):
            with self.assertRaises(ValueError):
                cohort(POLICY["APP"], sha, bad)
        with patch.dict(DELIVERY["POLICY"], {"check": unittest.mock.Mock(return_value=0)}):
            check = DELIVERY["POLICY"]["check"]
            for percentage, token in [(5, inside), (1, outside)]:
                with self.assertRaises(ValueError):
                    stage(self.folder, output, self.trust, percentage, token)
            payload.write_bytes(b"replaced")
            with self.assertRaisesRegex(ValueError, "changed"):
                stage(self.folder, output, self.trust, 1, inside)
            payload.write_bytes(b"synthetic")
            check.side_effect = [0, 1]
            with self.assertRaisesRegex(ValueError, "Authorization"):
                stage(self.folder, output, self.trust, 1, inside)
            self.assertFalse(output.exists())
            check.side_effect = None
            stage(self.folder, output, self.trust, 1, inside)
            self.assertEqual(set(p.name for p in output.iterdir()), {"release.apk", "receipt.json"})
            self.assertNotIn(inside, (output / "receipt.json").read_text())
            self.assertEqual(POLICY["digest"](output / "release.apk"), sha)

    def test_hold_and_excluded_are_never_go(self):
        self.assertEqual(self.check(), 1)
        self.complete()
        self.review["decision"] = "Excluded"
        self.assertEqual(self.check(), 1)
        self.review["decision"] = "Go"
        self.review["matrix"]["mr"]["4GB"] = "Hold"
        self.assertEqual(self.check(), 1)

    def test_artifact_or_review_evidence_change_invalidates_decision(self):
        self.complete()
        (self.folder / "evidence/D1.md").write_text("changed")
        with self.assertRaisesRegex(ValueError, "D1"):
            self.check()
        (self.folder / "unsigned.apk").write_bytes(b"replaced")
        with self.assertRaisesRegex(ValueError, "unsigned.apk"):
            self.check()
        (self.folder / "build.json").write_text("{}")
        with self.assertRaisesRegex(ValueError, "Build record"):
            self.check()

    def test_report_text_must_identify_the_exact_candidate_even_after_rehash(self):
        self.complete()
        report = self.folder / "evidence/D1.md"
        for package, apk in ((POLICY["APP"] + ".connected", APK), ("other." + POLICY["APP"], APK),
                             (POLICY["APP"], PIN), (POLICY["APP"], APK + "b")):
            report.write_text(f"{package}\n{apk}")
            self.review["evidence_sha256"]["D1"] = POLICY["digest"](report)
            with self.subTest(package=package, apk=apk), self.assertRaisesRegex(ValueError, "D1 report"):
                self.check()

    def test_empty_matrix_is_not_evidence_and_linked_inputs_are_rejected(self):
        self.complete()
        matrix_file = self.folder / "evidence/devices.csv"
        matrix_file.write_text(matrix_file.read_text().splitlines()[0] + "\n")
        self.assertIsNone(POLICY["evidence_hashes"](self.folder, "standard", 1)["devices"])
        self.complete()
        for path in (self.folder / "evidence", self.folder / "evidence/rollback.md", self.folder / "unsigned.apk"):
            other = self.folder.parent / path.name
            path.rename(other)
            path.symlink_to(other)
            with self.subTest(path=path), self.assertRaisesRegex(ValueError, "Linked"):
                self.check()
            path.unlink()
            other.rename(path)

    def test_connected_requires_additional_gates(self):
        self.complete("connected")
        self.assertEqual(self.blockers(), [])
        for gate in POLICY["SCREENING"]:
            with self.subTest(gate=gate), patch.dict(self.review["evidence_sha256"], {gate: None}):
                self.assertTrue(self.blockers())
        del self.review["evidence_sha256"]["D2"]
        with self.assertRaises(ValueError):
            self.blockers()

    def test_review_cannot_add_capabilities_or_omit_configurations(self):
        self.complete()
        with patch.dict(self.review["scope"], {"features": ["automatic-ending"]}), self.assertRaises(ValueError):
            self.blockers()
        del self.review["matrix"]["hi-Latn"]
        with self.assertRaises(ValueError):
            self.blockers()
        with self.assertRaises(ValueError):
            json.loads('{"decision":"Hold","decision":"Go"}', object_pairs_hook=POLICY["unique"])

    def test_safety_stops_and_incomplete_rollback(self):
        self.complete()
        with patch.dict(self.facts, {"reproduced": False}):
            self.assertTrue(self.blockers())
        for key, value in [("stop_events", ["unauthorized-exposure"]),
                           ("open_defects", ["unresolved"]), ("signer_sha256", None)]:
            with self.subTest(key=key), patch.dict(self.review, {key: value}):
                self.assertTrue(self.blockers())
        self.facts["version_name"] = "1.19.0-dec-preview-connected"
        self.assertTrue(self.blockers())
        self.facts.update(version_name="2.0", modified_inputs=True)
        self.assertTrue(self.blockers())

    def test_rollback_requires_matching_package_owner_witness_and_report(self):
        for key, value in (("owner", "someone"), ("witness", " OPS "), ("package", "other"),
                           ("apk_sha256", PIN), ("date", "2999-01-01"), ("report_sha256", PIN)):
            self.complete()
            self.edit_record("rollback", lambda r: r.update({key: value}))
            with self.subTest(key=key), self.assertRaises(ValueError):
                self.blockers()
        self.complete()
        self.review["rollback_owner"] = " "
        with self.assertRaises(ValueError):
            self.blockers()

    def test_every_failed_rehearsal_step_holds_release(self):
        for step in (*POLICY["REHEARSAL"], "screening_disabled"):
            self.complete("connected")
            self.edit_record("rollback", lambda r: r["checks"].update({step: False}))
            with self.subTest(step=step):
                self.assertIn("Rollback rehearsal failed", self.blockers())
        self.complete("connected")
        self.edit_record("rollback", lambda r: r["checks"].pop("screening_disabled"))
        with self.assertRaises(ValueError):
            self.blockers()

    def test_monitoring_is_bound_to_the_prior_approval_and_observation_period(self):
        for key, value in (("approval_sha256", PIN), ("stage_percent", 25), ("observed_installations", 0),
                           ("observed_installations", True), ("incidents", {}), ("date", "2000-01-01")):
            self.complete(stage=5)
            self.edit_record("stage-1", lambda r: r.update({key: value}))
            with self.subTest(key=key), self.assertRaises(ValueError):
                self.blockers()
        self.complete(stage=5)
        (self.folder / "evidence/stage-1.md").write_text("new observation")
        with self.assertRaisesRegex(ValueError, "report"):
            self.blockers()

    def test_monitoring_cannot_hide_incidents_behind_an_empty_review_stop_list(self):
        for event in POLICY["INCIDENTS"]:
            self.complete(stage=25)
            self.edit_record("stage-5", lambda r: r["incidents"].update({event: 1}))
            with self.subTest(event=event):
                self.assertIn("Stop event reported at 5%", self.blockers())
        for bad in (-1, False, "0", None):
            self.complete(stage=5)
            self.edit_record("stage-1", lambda r: r["incidents"].update(false_coverage=bad))
            with self.assertRaises(ValueError):
                self.blockers()

    def test_invalid_or_missing_external_stop_list_fails_closed(self):
        path = self.trust / "stopped-apks.json"
        for text in ("[]", '{"bad":"operator_hold"}', json.dumps({APK: "unknown"})):
            path.write_text(text)
            with self.assertRaises(ValueError):
                POLICY["stopped"](self.trust, self.review, self.facts)
        path.unlink()
        with self.assertRaises(FileNotFoundError):
            POLICY["stopped"](self.trust, self.review, self.facts)
        path.symlink_to(self.folder / "build.json")
        with self.assertRaises(ValueError):
            POLICY["stopped"](self.trust, self.review, self.facts)

    def test_monitoring_after_full_rollout_is_bound_to_the_final_review(self):
        self.complete(stage=100)
        raw = json.dumps(self.review).encode()
        record = POLICY["operations_template"]("standard", "stage-100")
        report = self.folder / "evidence/stage-100.md"
        report.write_text("Synthetic final monitoring")
        record.update(apk_sha256=APK, date=self.review["date"], report_sha256=POLICY["digest"](report),
                      approval_sha256=hashlib.sha256(raw).hexdigest(), observed_installations=8,
                      incidents=dict.fromkeys(POLICY["INCIDENTS"], 0))
        validate = partial(POLICY["operations_result"], self.folder, "stage-100", record, self.review, "standard")
        self.assertIsNone(validate(raw))
        with self.assertRaisesRegex(ValueError, "monitoring approval"):
            validate(raw + b" ")
        record["incidents"]["emergency_interference"] = 1
        self.assertEqual(validate(raw), "Stop event reported at 100%")

    def test_each_stage_requires_evidence_from_all_previous_reviews(self):
        for stage in POLICY["STAGES"]:
            self.complete(stage=stage)
            self.assertEqual(self.blockers(), [])
        for key in ("stage-1", "stage-5", "stage-25", "approval-1", "approval-5", "approval-25"):
            with patch.dict(self.review["evidence_sha256"], {key: None}):
                self.assertTrue(self.blockers())
        for invalid in (True, 2, 101):
            with patch.dict(self.review, {"stage_percent": invalid}), self.assertRaises(ValueError):
                self.blockers()

    def test_physical_matrix_rejects_missing_tiers_emulators_and_different_apks(self):
        valid = list(matrix(False))
        for rows in [valid[:-1], valid + [valid[1]], [valid[0]] + [r for r in valid[1:] if r[5] != "33"]]:
            with self.assertRaises(ValueError):
                POLICY["devices"](iter(rows), "standard", APK)
        for col, value in [(0, PIN), (1, "emulator"), (6, "unknown"), (8, "0"),
                           (10, "unverified"), (11, "fail")]:
            rows = list(matrix(False))
            rows[1][col] = value
            with self.subTest(col=col), self.assertRaises(ValueError):
                POLICY["devices"](iter(rows), "standard", APK)
        for col, value in [(2, "vendor"), (9, "0")]:
            rows = list(matrix(False))
            for row in rows[1:]:
                row[col] = value
            with self.assertRaises(ValueError):
                POLICY["devices"](iter(rows), "standard", APK)

    def test_d2_thresholds_per_configuration(self):
        for key, value in [("eligible", "49"), ("wrong_rejections", "1"), ("missed_deadlines", "1"),
                           ("p95_ms", "500"), ("d2", "fail"), ("attempts", "49"), ("callbacks", "49"),
                           ("lookup_failure", "0"), ("conflict", "51"), ("no_callback", "unverified"),
                           ("role_loss", "fail"), ("withheld", "fail"), ("contact", "fail")]:
            rows = list(matrix(True))
            rows[-1][rows[0].index(key)] = value
            with self.subTest(key=key), self.assertRaises(ValueError):
                POLICY["devices"](iter(rows), "connected", APK)

    def test_qualification_bound_to_apk_model_reports_and_exact_scope(self):
        for change in (lambda d: d.update(apk_sha256=PIN), lambda d: d.update(classifier_sha256=PIN),
                       lambda d: d["packs_sha256"].update({"4.1.0": APK}),
                       lambda d: d["reports_passed"].pop("screening-policy"),
                       lambda d: d["reports_passed"].update({"channel": 1}),
                       lambda d: d["unedited_files"]["6-8GB"].pop("hi-Latn/speech/1.9.5-dev-base"),
                       lambda d: d["fluent_reviewers"].update(hi=["alone"]),
                       lambda d: d["text"]["en"].update(raw="unexpected")):
            self.complete("connected")
            self.edit_record("qualification", change)
            with self.assertRaisesRegex(ValueError, "qualification|reviewers|outcome"):
                self.blockers()

    def test_qualification_misses_hold_the_entire_package(self):
        self.complete()
        for path, value in (
                ("reports_passed/privacy-legal", False), ("fluent_reviewers/en", ["A", " a "]),
                ("text/mr/scam_danger", 44), ("text/hi-Latn/genuine_danger", 2), ("text/en/scams", 49),
                ("text/hi/genuine_danger", True), ("upi/pay/external_actions", 1), ("upi/invalid/correct", 29),
                ("speed/4GB/text_p95_ms", 501), ("speed/6-8GB/cold_help_p95_ms", 2001),
                ("speed/above-8GB/battery_and_thermal_reported", False),
                ("pilot/guided_verified", 51), ("pilot/generic_verified", 46), ("pilot/guided_completed", 60),
                ("pilot/help_unaided_20s", 27), ("pilot/talkback", 0), ("pilot/participants/hi", 7)):
            def update(data):
                *parts, key = path.split("/")
                for part in parts:
                    data = data[part]
                data[key] = value
            self.complete()
            self.edit_record("qualification", update)
            with self.subTest(path=path):
                self.assertIn("Qualification failed", str(self.blockers()))

    def test_unedited_ocr_speech_meaning_and_strict_p95(self):
        for key, value in (("unseen_speakers", 19), ("action_polarity_correct", 94), ("protective", 29),
                           ("protective_auto_eligible", 1), ("amount_errors", -1), ("p95_latency_ms", 800),
                           ("p95_duration_ms", 0), ("scam_danger", 44)):
            self.complete()
            name = "hi-Latn/speech/1.32.0-hindi"
            self.edit_record("qualification", lambda d: d["unedited_files"]["4GB"][name].update({key: value}))
            with self.subTest(key=key):
                self.assertIn(f"4GB/{name}", str(self.blockers()))
        self.complete()
        self.edit_record("qualification", lambda d: d["unedited_files"]["6-8GB"]["en/ocr/4.1.0"].update(genuine_danger=2))
        self.assertIn("6-8GB/en/ocr/4.1.0", str(self.blockers()))

    def test_legacy_records_remain_readable_but_cannot_authorize_new_rollouts(self):
        for track in ("standard", "connected"):
            self.complete(track)
            self.review["schema"] = 1
            self.review["evidence_sha256"].pop("qualification")
            if track == "connected":
                device = self.folder / "evidence/devices.csv"
                with device.open("w", newline="") as out:
                    csv.writer(out).writerows(row[:-12] for row in matrix(True))
                self.review["evidence_sha256"]["devices"] = POLICY["digest"](device)
            self.assertEqual(self.blockers(), ["Legacy review lacks structured qualifications"])
            self.assertEqual(self.check(self.trust), 1)

    def test_model_inventory_and_reader_pins_match_payload(self):
        apk = self.folder / "unsigned.apk"
        pins = list(POLICY["QUALIFICATION"]["PACKS"].values())
        self.facts["assets_sha256"]["scam_model.json"] = hashlib.sha256(b"model").hexdigest()
        for data, digests in [(b"model", pins[:-1]), (b"different", pins)]:
            with ZipFile(apk, "w") as z:
                z.writestr("classes.dex", " ".join(digests))
                z.writestr("assets/scam_model.json", data)
            with self.assertRaises(ValueError):
                POLICY["verify_models"](apk, self.facts)

    def test_links_cannot_supply_reviewer_trust(self):
        self.complete()
        for name in ("allowed_signers", "apk-cert.sha256"):
            link = self.trust / name
            link.symlink_to(self.folder / "build.json")
            with self.assertRaisesRegex(ValueError, "link"):
                self.check(self.trust)
            link.unlink()

    def reviewers(self):
        for role in POLICY["ROLES"]:
            key = self.trust / role
            subprocess.run(["ssh-keygen", "-q", "-t", "ed25519", "-N", "", "-f", key], check=True)
            with (self.trust / "allowed_signers").open("a") as out:
                out.write(role + " " + key.with_suffix(".pub").read_text())

    def sign_all(self):
        raw = json.dumps(self.review).encode()
        (self.folder / "review.json").write_bytes(raw)
        for role in POLICY["ROLES"]:
            self.sign(role, self.trust / role, raw)

    def test_signed_hold_and_excluded_never_authorize_rollout(self):
        self.reviewers()
        for decision in ("Hold", "Excluded"):
            self.review["decision"] = decision
            self.sign_all()
            self.assertEqual(self.check(self.trust), 1)
            self.review["open_defects"].append("changed")
            quiet = partial(subprocess.check_output, stderr=subprocess.PIPE)
            with patch("subprocess.check_output", quiet), self.assertRaises(subprocess.CalledProcessError):
                self.check(self.trust)

    def test_preflight_checks_previous_signatures_apk_and_stops_without_authorizing(self):
        self.complete(stage=5)
        raw = json.dumps(self.review).encode()
        (self.folder / "review.json").write_bytes(raw)
        preflight = partial(POLICY["check"], self.folder, self.trust, preflight=True)
        env = POLICY["check"].__globals__
        with patch.dict(env, {"check_signatures": unittest.mock.Mock(), "check_apk": unittest.mock.Mock()}), \
                contextlib.redirect_stdout(io.StringIO()) as log:
            self.assertEqual(preflight(), 1)
            prior = self.folder / "prior/1"
            env["check_signatures"].assert_called_once_with(prior, (prior / "review.json").read_bytes(), self.trust)
            env["check_apk"].assert_called_once_with(self.folder, self.review, self.facts, self.trust)
            self.assertIn("ready for reviewer signatures", log.getvalue())
            self.assertIn(hashlib.sha256(raw).hexdigest(), log.getvalue())
            self.assertNotIn("Go for", log.getvalue())
            log.truncate(0)
            (self.trust / "stopped-apks.json").write_text(json.dumps({APK: "operator_hold"}))
            self.assertEqual(preflight(), 1)
            self.assertIn("stopped", log.getvalue())
            self.assertNotIn("ready for reviewer signatures", log.getvalue())
            (self.folder / "evidence/stage-5.json").symlink_to(self.folder / "absent")
            with self.assertRaisesRegex(ValueError, "Linked"):
                preflight()
        self.assertEqual((self.folder / "review.json").read_bytes(), raw)

    def test_stage_handoff_preserves_every_signature_and_never_auto_approves(self):
        # Real reviewer signatures on synthetic data. APK identity has a separate integration test.
        self.complete("connected")
        self.reviewers()
        (self.folder / "release.apk").write_bytes(b"fixture")
        (self.folder / "private.txt").write_text("unrelated fixture")
        advance = ADVANCE["advance"]
        env = ADVANCE["POLICY"]["check"].__globals__
        with patch.dict(env, {"check_apk": lambda *_: None, "SOURCE": POLICY["SOURCE"]}), \
                contextlib.redirect_stdout(io.StringIO()):
            for stage in POLICY["STAGES"]:
                self.assertEqual(self.review["stage_percent"], stage)
                original = self.folder
                output = original.parent / f"after-{stage}"
                with self.assertRaises(ValueError):
                    advance(original, original, self.trust)
                self.review.update(decision="Go", matrix={lang: dict.fromkeys(POLICY["TIERS"], "Go")
                                                          for lang in POLICY["LANGUAGES"]})
                self.sign_all()
                raw = (original / "review.json").read_bytes()
                if stage == 100:
                    self.operations("connected", "stage-100")
                    self.assertEqual(ADVANCE["POLICY"]["check"](original, self.trust, monitor=True), 0)
                    with self.assertRaisesRegex(ValueError, "below 100"):
                        advance(original, output, self.trust)
                    break
                with self.assertRaisesRegex(ValueError, "Missing"):
                    advance(original, output, self.trust)
                gate = f"stage-{stage}"
                self.operations("connected", gate)
                path = POLICY["evidence_path"](original, gate)
                data = json.loads(path.read_bytes())
                data["incidents"]["false_coverage"] = 1
                path.write_text(json.dumps(data))
                with self.assertRaisesRegex(ValueError, "monitored"):
                    advance(original, output, self.trust)
                self.assertFalse(output.exists())
                self.operations("connected", gate)
                advance(original, output, self.trust)
                self.assertFalse((output / "private.txt").exists())
                self.assertEqual((original / "review.json").read_bytes(), raw)
                prior = output / "prior" / str(stage)
                self.assertEqual((prior / "review.json").read_bytes(), raw)
                for role in POLICY["ROLES"]:
                    sig = role + ".sig"
                    self.assertEqual((prior / sig).read_bytes(), (original / sig).read_bytes())
                    self.assertFalse((output / sig).exists())
                self.folder = output
                self.review = json.loads((output / "review.json").read_bytes())
                self.assertEqual(self.review["decision"], "Hold")
                self.assertTrue(all(set(row.values()) == {"Hold"} for row in self.review["matrix"].values()))
                self.assertEqual(self.check(), 1)

    def test_no_self_supplied_trust(self):
        self.complete()
        for value in (None, self.folder / "trust"):
            with self.assertRaisesRegex(ValueError, "independent"):
                self.check(value)

    def test_four_distinct_signatures_bind_exact_review_and_role(self):
        self.complete()
        raw = json.dumps(self.review).encode()
        allowed = self.trust / "allowed_signers"
        for role in POLICY["ROLES"]:
            key = self.trust / role
            subprocess.run(["ssh-keygen", "-q", "-t", "ed25519", "-N", "", "-f", key], check=True)
            with allowed.open("a") as out:
                out.write(role + " " + key.with_suffix(".pub").read_text())
            self.sign(role, key, raw)
        verify = POLICY["check_signatures"]
        verify(self.folder, raw, self.trust)
        quiet = partial(subprocess.check_output, stderr=subprocess.PIPE)
        with patch("subprocess.check_output", quiet), self.assertRaises(subprocess.CalledProcessError):
            verify(self.folder, raw + b" ", self.trust)
        with allowed.open("a") as out:
            out.write("independent-qa " + (self.trust / "engineering.pub").read_text())
        self.sign("independent-qa", self.trust / "engineering", raw)
        with self.assertRaisesRegex(ValueError, "distinct"):
            verify(self.folder, raw, self.trust)

    def test_prior_stage_signatures_cannot_be_skipped_or_replayed(self):
        self.complete(stage=100)
        for role in POLICY["ROLES"]:
            key = self.trust / role
            subprocess.run(["ssh-keygen", "-q", "-t", "ed25519", "-N", "", "-f", key], check=True)
            with (self.trust / "allowed_signers").open("a") as out:
                out.write(role + " " + key.with_suffix(".pub").read_text())
            for stage in (1, 5, 25):
                path = POLICY["evidence_path"](self.folder, f"approval-{stage}")
                self.sign(role, key, path.read_bytes(), path.parent)
        verify = POLICY["check_prior_reviews"]
        verify(self.folder, self.review, self.facts, self.trust)
        first = self.folder / "prior/1/engineering.sig"
        first.write_bytes((self.folder / "prior/5/engineering.sig").read_bytes())
        quiet = partial(subprocess.check_output, stderr=subprocess.PIPE)
        with patch("subprocess.check_output", quiet), self.assertRaises(subprocess.CalledProcessError):
            verify(self.folder, self.review, self.facts, self.trust)

    def test_prior_review_must_match_candidate_stage_decision_and_date(self):
        self.complete(stage=5)
        self.review["date"] = "2025-01-01"
        path = POLICY["evidence_path"](self.folder, "approval-1")
        original = dict(json.loads(path.read_bytes()), date="2024-12-31")
        for field, value in (("decision", "Hold"), ("stage_percent", 5), ("build_sha256", PIN),
                             ("release_apk_sha256", PIN), ("signer_sha256", APK), ("date", "2025-01-02")):
            path.write_text(json.dumps(dict(original, **{field: value})))
            self.review["evidence_sha256"]["approval-1"] = POLICY["digest"](path)
            with self.subTest(field=field), self.assertRaises(ValueError):
                POLICY["check_prior_reviews"](self.folder, self.review, self.facts, self.trust)

    def sign(self, role, key, raw, folder=None):
        result = subprocess.check_output(["ssh-keygen", "-q", "-Y", "sign", "-f", key,
                                          "-n", "cybersentinel-m7-" + role], input=raw)
        ((folder or self.folder) / (role + ".sig")).write_bytes(result)

    def test_complete_synthetic_review_reaches_required_verifiers(self):
        # Real Android package inspection is exercised by prepare-release. No APK is signed here.
        self.complete()
        for name in ("unsigned.apk", "release.apk"):
            with ZipFile(self.folder / name, "w") as z:
                z.writestr("classes.dex", " ".join(POLICY["QUALIFICATION"]["PACKS"].values()))
                z.writestr("assets/scam_model.json", b"model")
        self.facts["assets_sha256"]["scam_model.json"] = hashlib.sha256(b"model").hexdigest()
        self.facts["sha256"]["unsigned.apk"] = POLICY["digest"](self.folder / "unsigned.apk")
        build = self.folder / "build.json"
        build.write_text(json.dumps(self.facts))
        self.review["build_sha256"] = POLICY["digest"](build)
        self.review["release_apk_sha256"] = POLICY["digest"](self.folder / "release.apk")
        devices = self.folder / "evidence/devices.csv"
        devices.write_text(devices.read_text().replace(APK, self.review["release_apk_sha256"]))
        for gate in POLICY["written_reports"]("standard"):
            path = POLICY["evidence_path"](self.folder, gate)
            path.write_text(path.read_text().replace(APK, self.review["release_apk_sha256"]))
        (self.folder / "evidence/qualification.json").write_text(
            json.dumps(qualification(self.facts, self.review["release_apk_sha256"])))
        self.operations("standard", "rollback")
        self.review["evidence_sha256"] = POLICY["evidence_hashes"](self.folder, "standard", 1)
        (self.trust / "apk-cert.sha256").write_text(PIN)
        manifest = ET.Element("manifest", versionName="2.0", versionCode="100")
        ET.SubElement(manifest, "uses-sdk", minSdkVersion="31", targetSdkVersion="36")
        checker = {"ANDROID": "", "inspect": lambda *_: manifest}
        def verify(args, **kwargs):
            if args[0] == "apksigner":
                return "Signer #1 certificate SHA-256 digest: " + PIN
            return ("Good signature with ED25519 key SHA256:" + args[args.index("-I")+1]).encode()
        with patch("runpy.run_path", return_value=checker), patch("subprocess.check_output", side_effect=verify) as calls:
            self.assertEqual(self.check(self.trust), 0)
            self.assertEqual([c.args[0][0] for c in calls.call_args_list], ["ssh-keygen"] * 4 + ["apksigner"])
            for key in (self.review["release_apk_sha256"], self.facts["sha256"]["unsigned.apk"]):
                (self.trust / "stopped-apks.json").write_text(json.dumps({key: "operator_hold"}))
                self.assertEqual(self.check(self.trust), 1)
            (self.trust / "stopped-apks.json").write_text(json.dumps({PIN: "false_coverage"}))
            self.assertEqual(self.check(self.trust), 0)
            with self.assertRaises(FileNotFoundError):
                self.check(self.trust, monitor=True)
            report = self.folder / "evidence/stage-1.md"
            report.write_text("Synthetic monitoring")
            record = POLICY["operations_template"]("standard", "stage-1")
            record.update(apk_sha256=self.review["release_apk_sha256"], date=self.review["date"],
                          report_sha256=POLICY["digest"](report), observed_installations=8,
                          approval_sha256=POLICY["digest"](self.folder / "review.json"),
                          incidents=dict.fromkeys(POLICY["INCIDENTS"], 0))
            report.with_suffix(".json").write_text(json.dumps(record))
            self.assertEqual(self.check(self.trust, monitor=True), 0)
            record["incidents"]["unintended_disconnect"] = 1
            report.with_suffix(".json").write_text(json.dumps(record))
            self.assertEqual(self.check(self.trust), 1)
            self.assertEqual(self.check(self.trust, monitor=True), 1)

    def test_changed_payload_or_untrusted_certificate(self):
        self.complete()
        for name in ("unsigned.apk", "release.apk"):
            with ZipFile(self.folder / name, "w") as z:
                z.writestr("classes.dex", name)
        self.review["release_apk_sha256"] = POLICY["digest"](self.folder / "release.apk")
        verify = POLICY["check_apk"]
        pin = self.trust / "apk-cert.sha256"
        pin.write_text(APK)
        with self.assertRaisesRegex(ValueError, "pin"):
            verify(self.folder, self.review, self.facts, self.trust)
        pin.write_text(PIN)
        certificate = "Signer #1 certificate DN: CN=M7 Disposable Test\nSigner #1 certificate SHA-256 digest: " + PIN
        with patch("subprocess.check_output", return_value=certificate), self.assertRaisesRegex(ValueError, "Disposable"):
            verify(self.folder, self.review, self.facts, self.trust)
        with patch("subprocess.check_output", return_value="Signer #1 certificate SHA-256 digest: " + PIN):
            with self.assertRaisesRegex(ValueError, "payload"):
                verify(self.folder, self.review, self.facts, self.trust)

    def test_repeat_build_must_match_both_outputs(self):
        output = self.folder / "app/build/outputs"
        apk = output / "apk/standard/release/app-standard-release-unsigned.apk"
        bundle = output / "bundle/standardRelease/app-standard-release.aab"
        for path in (apk, bundle):
            path.parent.mkdir(parents=True)
            path.write_bytes(b"fixture")
        digest = POLICY["digest"]
        hashes = {"unsigned.apk": digest(apk), "unsigned.aab": digest(bundle)}
        with patch("subprocess.run") as run:
            BUILD["reproduce"](self.folder, "standard", hashes, digest)
            self.assertIn("--no-build-cache", run.call_args.args[0])
            for path in (apk, bundle):
                path.write_bytes(b"different")
                with self.assertRaisesRegex(ValueError, "rebuild differs"):
                    BUILD["reproduce"](self.folder, "standard", hashes, digest)
                path.write_bytes(b"fixture")

    def test_insufficient_elf_alignment_and_missing_jvm_reports(self):
        for output in (b"", b" LOAD 0 0x4000\n LOAD 0 0x1000"):
            with patch("subprocess.check_output", return_value=output), self.assertRaises(ValueError):
                BUILD["native_alignment"](b"fixture")
        with self.assertRaises(ValueError):
            BUILD["test_counts"](self.folder)

    def test_inventory_checks_nested_licenses_by_relative_path(self):
        assets = self.folder / "app/src/main/assets"
        (assets / "licenses").mkdir(parents=True)
        files = {"scam_model.json": b"model", "licenses/font.txt": b"font license"}
        for name, data in files.items():
            (assets / name).write_bytes(data)
        apk, bundle = self.folder / "unsigned.apk", self.folder / "unsigned.aab"
        for path, prefix in [(apk, ""), (bundle, "base/")]:
            with ZipFile(path, "w") as archive:
                for name, data in files.items():
                    archive.writestr(prefix + "assets/" + name, data)
        self.assertEqual(BUILD["inventory"](apk, bundle, self.folder)["assets_sha256"],
                         {name: hashlib.sha256(data).hexdigest() for name, data in files.items()})
        (assets / "licenses/font.txt").write_bytes(b"changed")
        with self.assertRaisesRegex(ValueError, "Asset differs"):
            BUILD["inventory"](apk, bundle, self.folder)

    def test_inventory_rejects_local_paths_and_model_drift(self):
        assets = self.folder / "app/src/main/assets"
        assets.mkdir(parents=True)
        (assets / "scam_model.json").write_bytes(b"model")
        apk, bundle = self.folder / "unsigned.apk", self.folder / "unsigned.aab"
        for path, prefix in [(apk, ""), (bundle, "base/")]:
            with ZipFile(path, "w") as archive:
                archive.writestr(prefix + "assets/scam_model.json", b"model")
                archive.writestr(prefix + "lib/arm64-v8a/libcs_media.so", str(self.folder.resolve()))
        with self.assertRaisesRegex(ValueError, "checkout path"):
            BUILD["inventory"](apk, bundle, self.folder)
        (assets / "scam_model.json").write_bytes(b"different bytes")
        with self.assertRaisesRegex(ValueError, "Asset differs"):
            BUILD["inventory"](apk, bundle, self.folder)

    def test_missing_engineering_metadata_and_wrong_version_are_rejected(self):
        for field, invalid in [("assets_sha256", {}), ("revision", "HEAD"), ("version_code", 0),
                               ("release_jvm_passed", 0), ("release_lint_issues", 1),
                               ("release_lint_issues", False), ("min_sdk", 31.0)]:
            with self.subTest(field=field), patch.dict(self.facts, {field: invalid}):
                build = self.folder / "build.json"
                build.write_text(json.dumps(self.facts))
                self.review["build_sha256"] = POLICY["digest"](build)
                with self.assertRaises(ValueError):
                    self.check()


if __name__ == "__main__":
    unittest.main()
