#!/usr/bin/env python3
"""Synthetic checks for M7. Never use these fixtures as release evidence."""
import contextlib
import csv
from functools import partial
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
               ["test", "50", "0", "0", "499", "pass"] if connected else [])


class ReviewTest(unittest.TestCase):
    def setUp(self):
        # SourceTest uses a real local repository. These tests use tiny stand-in build files.
        self.enterContext(patch.dict(POLICY["SOURCE"], {"verify": lambda *_: None}))
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.folder = Path(tmp.name) / "packet"
        self.trust = Path(tmp.name) / "trust"
        self.trust.mkdir()
        (self.folder / "evidence").mkdir(parents=True)
        for name in POLICY["FILES"]:
            (self.folder / name).write_text(name)
        self.facts = {"package": POLICY["APP"], "track": "standard", "version_name": "2.0",
                      "revision": "c" * 40, "modified_inputs": False, "version_code": 100,
                      "min_sdk": 31, "target_sdk": 36, "assets_sha256": {"scam_model.json": APK},
                      "release_jvm_passed": 151, "release_lint_issues": 0, "apk_zipalign_kb": 16,
                      "elf_load_alignment": {"fixture.so": 16384},
                      "sha256": {n: POLICY["digest"](self.folder / n) for n in POLICY["FILES"]}}
        build = self.folder / "build.json"
        build.write_text(json.dumps(self.facts))
        self.review = POLICY["draft"](self.facts, POLICY["digest"](build))

    def complete(self, track="standard", stage=1):
        self.facts.update(track=track, package=POLICY["PACKAGES"][track])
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
            else:
                path.write_text("Synthetic " + gate)
        self.review["evidence_sha256"] = POLICY["evidence_hashes"](self.folder, track, stage)

    def blockers(self):
        return POLICY["blockers"](self.folder, self.review, self.facts)

    def check(self, trust=None):
        (self.folder / "review.json").write_text(json.dumps(self.review))
        with contextlib.redirect_stdout(io.StringIO()):
            return POLICY["check"](self.folder, trust)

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
        for key, value in [("rollback_owner", " "), ("stop_events", ["unauthorized-exposure"]),
                           ("open_defects", ["unresolved"]), ("signer_sha256", None)]:
            with self.subTest(key=key), patch.dict(self.review, {key: value}):
                self.assertTrue(self.blockers())
        self.facts["version_name"] = "1.19.0-dec-preview-connected"
        self.assertTrue(self.blockers())
        self.facts.update(version_name="2.0", modified_inputs=True)
        self.assertTrue(self.blockers())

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
        for col, value in [(-5, "49"), (-4, "1"), (-3, "1"), (-2, "500"), (-1, "fail")]:
            rows = list(matrix(True))
            rows[-1][col] = value
            with self.subTest(col=col), self.assertRaises(ValueError):
                POLICY["devices"](iter(rows), "connected", APK)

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
                z.writestr("classes.dex", b"fixture")
        self.facts["sha256"]["unsigned.apk"] = POLICY["digest"](self.folder / "unsigned.apk")
        build = self.folder / "build.json"
        build.write_text(json.dumps(self.facts))
        self.review["build_sha256"] = POLICY["digest"](build)
        self.review["release_apk_sha256"] = POLICY["digest"](self.folder / "release.apk")
        devices = self.folder / "evidence/devices.csv"
        devices.write_text(devices.read_text().replace(APK, self.review["release_apk_sha256"]))
        self.review["evidence_sha256"]["devices"] = POLICY["digest"](devices)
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
        with patch("subprocess.check_output", return_value="Signer #1 certificate SHA-256 digest: " + PIN):
            with self.assertRaisesRegex(ValueError, "payload"):
                verify(self.folder, self.review, self.facts, self.trust)

    def test_insufficient_elf_alignment_and_missing_jvm_reports(self):
        for output in (b"", b" LOAD 0 0x4000\n LOAD 0 0x1000"):
            with patch("subprocess.check_output", return_value=output), self.assertRaises(ValueError):
                BUILD["native_alignment"](b"fixture")
        with self.assertRaises(ValueError):
            BUILD["test_counts"](self.folder)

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
                               ("release_jvm_passed", 0), ("release_lint_issues", 1)]:
            with self.subTest(field=field), patch.dict(self.facts, {field: invalid}):
                build = self.folder / "build.json"
                build.write_text(json.dumps(self.facts))
                self.review["build_sha256"] = POLICY["digest"](build)
                with self.assertRaises(ValueError):
                    self.check()


if __name__ == "__main__":
    unittest.main()
