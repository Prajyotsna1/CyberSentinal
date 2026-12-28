#!/usr/bin/env python3
"""Validate one M7 direct APK review. Only a complete, signed Go returns zero."""
import argparse
import csv
from datetime import date
import hashlib
import io
import json
from pathlib import Path
import re
import runpy
import subprocess
import tarfile
from zipfile import BadZipFile, ZipFile

ROOT = Path(__file__).resolve().parents[1]
SOURCE = runpy.run_path(str(ROOT / "scripts/release-source.py"))
QUALIFICATION = runpy.run_path(str(ROOT / "scripts/release-qualification.py"))
APP = "com.example.scamcallmonitor"
PACKAGES = {"standard": APP, "connected": APP + ".connected"}
FILES = ("unsigned.apk", "unsigned.aab", "source.tar.gz", "inputs.sha256", "dependencies.txt")
ROLES = ("engineering", "independent-qa", "privacy-legal", "release-owner")
STAGES = (1, 5, 25, 100)
BASE = ("devices", "M0", "M2-core", "M2-media", "M2-speed", "M2-usability", "D1", "D6", "accessibility",
        "two-speaker-review", "help-destinations", "licences", "privacy-legal", "signing",
        "channel", "closed-testing", "rollback")
SCREENING = ("M1", "D2", "screening-policy")
LANGUAGES = QUALIFICATION["LANGUAGES"]
TIERS = QUALIFICATION["TIERS"]
INCIDENTS = ("unintended_disconnect", "emergency_interference", "unauthorized_exposure",
             "screening_deadline_pattern", "false_coverage")
REHEARSAL = ("distribution_halted", "upgrade_verified", "calling_available", "help_available")


def digest(path):
    with path.open("rb") as data:
        return hashlib.file_digest(data, "sha256").hexdigest()


def gates(track, stage, schema=2):
    required = BASE + (SCREENING if track == "connected" else ())
    if schema == 2:
        required += ("qualification",)
    return required + tuple(gate for n in STAGES if n < stage for gate in (f"approval-{n}", f"stage-{n}"))


def written_reports(track):
    return [gate for gate in gates(track, 1) if gate not in ("devices", "qualification", "rollback")]


def scope(track):
    screening = track == "connected"
    return {"package": PACKAGES[track], "channel": "direct-apk",
            "provider": "android-call-screening" if screening else "none",
            "features": ["offline-checks", "manual-help"] + (["incoming-screening"] if screening else []),
            "excluded": ["accounts", "dialler", "live-warnings", "automatic-ending", "lab", "pilot"]
                        + ([] if screening else ["incoming-screening"]),
            "limitations": "Compact arm64. Optional file readers require verified local packs. No call audio."}


def draft(facts, build_hash):
    track = facts["track"]
    return {"schema": 2, "build_sha256": build_hash, "scope": scope(track),
            "decision": "Hold", "date": date.today().isoformat(), "stage_percent": 1,
            "release_apk_sha256": None, "signer_sha256": None,
            "matrix": {lang: dict.fromkeys(TIERS, "Hold") for lang in LANGUAGES},
            "evidence_sha256": dict.fromkeys(gates(track, 1)),
            "rollback_owner": None, "open_defects": [], "stop_events": []}


def require(condition, reason):
    if not condition:
        raise ValueError(reason)


def unique(pairs):
    obj = dict(pairs)
    require(len(obj) == len(pairs), "Duplicate JSON key")
    return obj


def packet_path(folder, *parts):
    """Only read regular files inside the packet, including optional monitoring inputs."""
    path = folder
    for part in parts:
        path = path / part
        require(not path.is_symlink(), f"Linked review input: {path.name}")
    require(not path.exists() or path.is_file(), f"Expected a regular file: {path.name}")
    return path


def verify_directory(folder, trust):
    require(trust is not None and not trust.resolve().is_relative_to(folder.resolve())
            and not folder.resolve().is_relative_to(trust.resolve()), "Supply independent --trust directory")
    for name in ("allowed_signers", "apk-cert.sha256", "stopped-apks.json"):
        require(not (trust / name).is_symlink(), f"Untrusted link for {name}")


def read_date(value):
    parsed = date.fromisoformat(value)
    require(value == parsed.isoformat(), "Expected a YYYY-MM-DD date")
    return parsed


def check_build(folder, review):
    build = packet_path(folder, "build.json")
    raw = build.read_bytes()
    require(hashlib.sha256(raw).hexdigest() == review["build_sha256"], "Build record changed")
    facts = json.loads(raw, object_pairs_hook=unique)
    track = facts["track"]
    require(track in PACKAGES and facts["package"] == PACKAGES[track], "Unsupported package")
    require(re.fullmatch(r"[0-9a-f]{40}|[0-9a-f]{64}", facts["revision"])
            and type(facts["modified_inputs"]) is bool and facts["version_name"].strip()
            and type(facts["version_code"]) is int and facts["version_code"] > 0
            and type(facts["min_sdk"]) is type(facts["target_sdk"]) is int
            and 31 == facts["min_sdk"] <= facts["target_sdk"]
            and "scam_model.json" in facts["assets_sha256"]
            and all(re.fullmatch("[0-9a-f]{64}", d) for d in facts["assets_sha256"].values()),
            "Incomplete source, SDK or model information")
    require(facts["sha256"].keys() == set(FILES), "Incomplete build inventory")
    for name in FILES:
        require(digest(packet_path(folder, name)) == facts["sha256"][name], f"Changed {name}")
    require(type(facts["release_jvm_passed"]) is int and facts["release_jvm_passed"] > 0
            and type(facts["release_lint_issues"]) is int and facts["release_lint_issues"] == 0
            and type(facts["apk_zipalign_kb"]) is int and facts["apk_zipalign_kb"] == 16
            and facts["elf_load_alignment"]
            and all(type(n) is int and n >= 16384 for n in facts["elf_load_alignment"].values()),
            "Incomplete release checks")
    if not facts["modified_inputs"]:
        SOURCE["verify"](ROOT, folder, facts["revision"])
    return facts


DEVICE_FIELDS = ("apk_sha256,kind,vendor,device,firmware,api,ram_tier,language,"
                 "india_dual_sim,current_stable,d1,d6").split(",")
CALL_FIELDS = ("carrier,eligible,wrong_rejections,missed_deadlines,p95_ms,d2,"
               "attempts,callbacks,allow,block,unmatched,conflict,cold_start,lookup_failure,"
               "withheld,contact,role_loss,no_callback").split(",")


def devices(rows, track, apk_hash, schema=2):
    connected = track == "connected"
    header = DEVICE_FIELDS + ((CALL_FIELDS if schema == 2 else CALL_FIELDS[:6]) if connected else [])
    require(next(rows, None) == header, "Wrong device matrix header")
    vendors, apis, coverage, stable = set(), set(), set(), set()
    configurations = set()
    dual_sim = False
    for n, row in enumerate(rows, 2):
        reason = f"Unqualified physical device row {n}"
        require(len(row) == len(header) and all(v.strip() == v and v for v in row), reason)
        data = dict(zip(header, row))
        require(data["apk_sha256"] == apk_hash and data["kind"] == "physical"
                and data["d1"] == data["d6"] == "pass" and data["india_dual_sim"] in ("0", "1")
                and data["current_stable"] in ("0", "1") and re.fullmatch("[0-9]{2}", data["api"]), reason)
        api = int(data["api"])
        require(api >= 31, reason)
        configuration = tuple(data.get(k) for k in
                              ("vendor", "device", "firmware", "api", "ram_tier", "language", "carrier"))
        require(configuration not in configurations, f"Duplicate configuration at row {n}")
        configurations.add(configuration)
        apis.add(api)
        if data["current_stable"] == "1":
            stable.add(api)
        vendors.add(data["vendor"].casefold())
        coverage.add((data["language"], data["ram_tier"]))
        dual_sim |= data["india_dual_sim"] == "1"
        if connected:
            require(data["d2"] == "pass" and re.fullmatch("[1-9][0-9]*", data["eligible"])
                    and int(data["eligible"]) >= 50 and data["wrong_rejections"] == "0"
                    and data["missed_deadlines"] == "0" and re.fullmatch("[0-9]+", data["p95_ms"])
                    and int(data["p95_ms"]) < 500, reason)
            if schema == 2:
                require(all(re.fullmatch("[1-9][0-9]*", data[key]) for key in CALL_FIELDS[6:14])
                        and int(data["attempts"]) >= int(data["callbacks"]) >= int(data["eligible"])
                        and all(int(data[key]) <= int(data["eligible"]) for key in CALL_FIELDS[8:14])
                        and all(data[key] == "pass" for key in CALL_FIELDS[14:]), reason)
    require(len(vendors) >= 3 and dual_sim and {31, 33, 34, 35, 36} <= apis
            and len(stable) == 1 and min(stable) >= 36, "Incomplete D1 physical coverage")
    require(coverage == {(lang, ram) for lang in LANGUAGES for ram in TIERS},
            "Device matrix does not cover the release scope")


def evidence_path(folder, gate):
    if gate.startswith("approval-"):
        return packet_path(folder, "prior", gate.removeprefix("approval-"), "review.json")
    if gate in ("rollback", "qualification") or gate.startswith("stage-"):
        return packet_path(folder, "evidence", gate + ".json")
    return packet_path(folder, "evidence", "devices.csv" if gate == "devices" else gate + ".md")


def operations_template(track, gate):
    record = {"package": PACKAGES[track], "apk_sha256": None, "date": None, "report_sha256": None}
    if gate == "rollback":
        checks = REHEARSAL + (("screening_disabled",) if track == "connected" else ())
        return dict(record, owner=None, witness=None, checks=dict.fromkeys(checks))
    stage = int(gate.removeprefix("stage-"))
    require(stage in STAGES, "Unknown monitoring stage")
    return dict(record, stage_percent=stage, approval_sha256=None,
                observed_installations=None, incidents=dict.fromkeys(INCIDENTS))


def operations_result(folder, gate, record, review, track, current_approval=None):
    """Validate the summary and its detailed report. Return any safety hold."""
    template = operations_template(track, gate)
    require(record.keys() == template.keys() and record["package"] == template["package"]
            and re.fullmatch("[a-f0-9]{64}", record["apk_sha256"])
            and record["apk_sha256"] == review["release_apk_sha256"], f"Wrong {gate} scope")
    report = packet_path(folder, "evidence", gate + ".md").read_bytes()
    require(report.strip() and b"\0" not in report and hashlib.sha256(report).hexdigest() == record["report_sha256"],
            f"Missing or changed {gate} report")
    observed = read_date(record["date"])
    latest = date.today() if current_approval is not None else read_date(review["date"])
    require(observed <= latest, f"{gate} evidence is too recent for this decision")
    if gate == "rollback":
        owner, witness = record["owner"], record["witness"]
        require(owner == review["rollback_owner"] and owner.strip() and witness.strip()
                and owner.strip().casefold() != witness.strip().casefold(), "Invalid rollback owner or witness")
        checks = record["checks"]
        require(checks.keys() == template["checks"].keys() and all(type(v) is bool for v in checks.values()),
                "Incomplete rollback exercise")
        if not all(checks.values()):
            return "Rollback rehearsal failed"
    else:
        stage = template["stage_percent"]
        approval = f"approval-{stage}"
        if current_approval is None:
            prior = evidence_path(folder, approval).read_bytes()
            approval_hash = review["evidence_sha256"][approval]
        else:
            require(stage == review["stage_percent"], "Wrong current monitoring stage")
            prior = current_approval
            approval_hash = hashlib.sha256(prior).hexdigest()
        require(type(record["stage_percent"]) is int and record["stage_percent"] == stage
                and record["approval_sha256"] == approval_hash == hashlib.sha256(prior).hexdigest(),
                f"Wrong {stage}% monitoring approval")
        issued = json.loads(prior, object_pairs_hook=unique)["date"]
        require(read_date(issued) <= observed, f"Monitoring predates {stage}% approval")
        counts = record["incidents"]
        require(type(record["observed_installations"]) is int and record["observed_installations"] > 0
                and counts.keys() == set(INCIDENTS) and all(type(v) is int and v >= 0 for v in counts.values()),
                f"Incomplete {stage}% monitoring")
        if any(counts.values()):
            return f"Stop event reported at {stage}%"
    return None


def stopped(trust, review, facts):
    # Operations can withdraw a previously signed decision without modifying the packet.
    path = trust / "stopped-apks.json"
    require(not path.is_symlink(), "Stop list must be managed inside the trust directory")
    entries = json.loads(path.read_bytes(), object_pairs_hook=unique)
    require(isinstance(entries, dict) and all(
        re.fullmatch("[a-f0-9]{64}", key) and value in INCIDENTS + ("operator_hold",)
        for key, value in entries.items()), "Invalid operations stop list")
    return any(value in entries for value in (review["release_apk_sha256"], facts["sha256"]["unsigned.apk"]))


def evidence_hashes(folder, track, stage, schema=2):
    require(type(stage) is int and stage in STAGES, "Unknown rollout stage")
    result = {}
    for name in gates(track, stage, schema):
        path = evidence_path(folder, name)
        # Preparation creates an empty device worksheet. It is not a result.
        if not path.is_file() or (name == "devices" and len(path.read_bytes().strip().splitlines()) < 2):
            result[name] = None
        else:
            result[name] = digest(path)
    return result


def blockers(folder, review, facts):
    track = facts["track"]
    template = draft(facts, review["build_sha256"])
    schema = review["schema"]
    require(review.keys() == template.keys() and type(schema) is int and schema in (1, 2)
            and review["scope"] == template["scope"], "Unexpected review scope or schema")
    stage = review["stage_percent"]
    require(type(stage) is int and stage in STAGES, "Unknown rollout stage")
    required = gates(track, stage, schema)
    require(set(required) == review["evidence_sha256"].keys(), "Wrong evidence list for track or stage")
    require(read_date(review["date"]) <= date.today(), "Future decision")
    states = {"Hold", "Excluded", "Go"}
    require(review["decision"] in states, "Invalid decision")
    matrix = review["matrix"]
    require(matrix.keys() == set(LANGUAGES) and all(row.keys() == set(TIERS)
            and set(row.values()) <= states for row in matrix.values()), "Invalid decision matrix")
    reasons = []
    if schema == 1:
        reasons.append("Legacy review lacks structured qualifications")
    if review["decision"] != "Go":
        reasons.append("Decision is " + review["decision"])
    if any(value != "Go" for row in matrix.values() for value in row.values()):
        reasons.append("Language or device tier still on Hold or Excluded")
    if "preview" in facts["version_name"].lower():
        reasons.append("Development preview version")
    if facts["modified_inputs"]:
        reasons.append("Release inputs differ from the committed revision")
    if schema == 2 and facts.get("reproduced") is not True:
        reasons.append("No matching independent APK and bundle rebuild")
    for field in ("release_apk_sha256", "signer_sha256"):
        require(review[field] is None or re.fullmatch("[a-f0-9]{64}", review[field]), f"Invalid {field}")
    if not review["release_apk_sha256"] or not review["signer_sha256"]:
        reasons.append("No signed release APK and certificate")
    if not isinstance(review["rollback_owner"], str) or not review["rollback_owner"].strip():
        reasons.append("No rollback owner")
    for field in ("open_defects", "stop_events"):
        require(isinstance(review[field], list), f"Invalid {field}")
        if review[field]:
            reasons.append(f"Unresolved {field.replace('_', ' ')}")
    missing = []
    for gate in required:
        expected = review["evidence_sha256"][gate]
        if expected is None:
            missing.append(gate)
            continue
        path = evidence_path(folder, gate)
        raw = path.read_bytes()
        require(hashlib.sha256(raw).hexdigest() == expected and raw.strip() and b"\0" not in raw,
                f"Missing or changed {gate} evidence")
        if gate == "devices":
            data = io.StringIO(raw.decode("utf-8"), newline="")
            devices(csv.reader(data, strict=True), track, review["release_apk_sha256"], schema)
        elif schema == 2 and gate in written_reports(track):
            # A report copied from a different APK still has a valid file hash.
            report = raw.decode("utf-8")
            package = re.escape(facts["package"])
            apk = review["release_apk_sha256"]
            require(apk and re.search(rf"(?<![\w.]){package}(?!\w|\.\w)", report)
                    and re.search(rf"(?<![0-9a-fA-F]){apk}(?![0-9a-fA-F])", report),
                    f"Wrong or missing package or signed APK digest in {gate} report")
        elif gate == "qualification":
            failures = QUALIFICATION["validate"](json.loads(raw, object_pairs_hook=unique), facts,
                                                  review["release_apk_sha256"], written_reports(track))
            if failures:
                reasons.append("Qualification failed for " + ", ".join(failures))
        elif gate == "rollback" or gate.startswith("stage-"):
            if gate.startswith("stage-") and review["evidence_sha256"][gate.replace("stage-", "approval-")] is None:
                continue  # The missing approval already blocks the decision.
            reason = operations_result(folder, gate, json.loads(raw, object_pairs_hook=unique), review, track)
            if reason:
                reasons.append(reason)
    if missing:
        reasons.append("Missing evidence for " + ", ".join(missing))
    return reasons


def verify_models(apk, facts):
    """Check the engineering inventory and the imported model pins against the payload."""
    with ZipFile(apk) as archive:
        assets = {name[7:]: hashlib.sha256(archive.read(name)).hexdigest() for name in archive.namelist()
                  if name.startswith("assets/") and not name.startswith("assets/dexopt/")}
        require(assets == facts["assets_sha256"], "Asset inventory differs from APK")
        pins = {value.encode() for value in QUALIFICATION["PACKS"].values()}
        for name in archive.namelist():
            if name.endswith(".dex"):
                data = archive.read(name)
                pins = {pin for pin in pins if pin not in data}
        require(not pins, "Missing expected file reader pins in APK")


def verify_certificate(folder, review, trust):
    final = packet_path(folder, "release.apk")
    require(digest(final) == review["release_apk_sha256"], "Release APK changed")
    pin = (trust / "apk-cert.sha256").read_text().strip()
    require(re.fullmatch("[0-9a-f]{64}", pin) and pin == review["signer_sha256"], "Wrong signer pin")
    certs = subprocess.check_output(["apksigner", "verify", "--print-certs", final], text=True)
    require(re.findall(r"^Signer #\d+ certificate SHA-256 digest: (\w+)$", certs, re.M) == [pin]
            and "android debug" not in certs.lower(), "Unexpected APK signer")
    return certs


def verify_signed_payload(folder, facts):
    final = packet_path(folder, "release.apk")
    # With minSdk 31 use APK signing blocks only. No archive entries can be added or replaced.
    with ZipFile(folder / "unsigned.apk") as original, ZipFile(final) as signed:
        require(len(set(signed.namelist())) == len(signed.namelist())
                and sorted(original.namelist()) == sorted(signed.namelist())
                and all(original.read(n) == signed.read(n) for n in original.namelist()),
                "Signed payload differs from the audited APK")
    verify_models(final, facts)
    checker = runpy.run_path(str(Path(__file__).with_name("check-packages.py")))
    try:
        manifest = checker["inspect"](final, facts["track"], False)
    except SystemExit as error:
        raise ValueError(f"Package audit failed: {error}") from error
    android = checker["ANDROID"]
    sdk = manifest.find("uses-sdk")
    require(manifest.get(android + "versionName") == facts["version_name"]
            and int(manifest.attrib[android + "versionCode"]) == facts["version_code"]
            and int(sdk.attrib[android + "minSdkVersion"]) == facts["min_sdk"]
            and int(sdk.attrib[android + "targetSdkVersion"]) == facts["target_sdk"],
            "Release version or SDK mismatch")


def check_apk(folder, review, facts, trust):
    certs = verify_certificate(folder, review, trust)
    require("m7 disposable test" not in certs.lower(), "Disposable test certificate on a production candidate")
    verify_signed_payload(folder, facts)


def check_signatures(folder, raw, trust):
    # The approved signers file is supplied independently by the release environment.
    keys = set()
    for role in ROLES:
        result = subprocess.check_output(
            ["ssh-keygen", "-Y", "verify", "-f", trust / "allowed_signers",
             "-I", role, "-n", "cybersentinel-m7-" + role, "-s", packet_path(folder, f"{role}.sig")],
            input=raw)
        key = re.search(rb"key (SHA256:\S+)", result)
        require(key and key[1] not in keys, "Four distinct reviewer keys required")
        keys.add(key[1])


def check_prior_reviews(folder, review, facts, trust):
    # Each signed step binds the preceding approvals as well as the observed rollout reports.
    previous_date = date.min
    for stage in STAGES:
        if stage == review["stage_percent"]:
            break
        gate = f"approval-{stage}"
        path = evidence_path(folder, gate)
        raw = path.read_bytes()
        require(hashlib.sha256(raw).hexdigest() == review["evidence_sha256"][gate],
                f"Changed {stage}% approval")
        prior = json.loads(raw, object_pairs_hook=unique)
        require(prior["stage_percent"] == stage and all(
            prior[key] == review[key] for key in ("build_sha256", "release_apk_sha256", "signer_sha256")),
            f"Wrong release or stage in {stage}% approval")
        require(not blockers(folder, prior, facts), f"No Go for {stage}%")
        issued = read_date(prior["date"])
        require(previous_date <= issued <= read_date(review["date"]), "Out-of-order approvals")
        previous_date = issued
        check_signatures(path.parent, raw, trust)


def check(folder, trust, show_hashes=False, monitor=False, preflight=False):
    raw = packet_path(folder, "review.json").read_bytes()
    review = json.loads(raw, object_pairs_hook=unique)
    facts = check_build(folder, review)
    if show_hashes:
        print(json.dumps(evidence_hashes(folder, facts["track"], review["stage_percent"], review["schema"]), indent=2))
        return 1  # Printing draft values never authorizes a rollout.
    reasons = blockers(folder, review, facts)
    if reasons:
        if trust is not None and review["decision"] != "Go" and not preflight:
            verify_directory(folder, trust)
            check_signatures(folder, raw, trust)
            print(f"Verified four signatures on {review['decision']}")
        elif review["decision"] != "Go":
            print("Reviewer signatures not verified")
        print(f"{facts['package']} · no rollout")
        for reason in reasons:
            print("-", reason)
        return 1
    verify_directory(folder, trust)
    SOURCE["scan"](ROOT, facts["revision"])
    if not preflight:
        check_signatures(folder, raw, trust)
    check_prior_reviews(folder, review, facts, trust)
    check_apk(folder, review, facts, trust)
    # Current observations follow the signed decision. They can stop a rollout,
    # never increase its scope. The next approval signs their digest.
    gate = f"stage-{review['stage_percent']}"
    path = evidence_path(folder, gate)
    report = packet_path(folder, "evidence", gate + ".md")
    if monitor or path.exists() or report.exists():
        record = json.loads(path.read_bytes(), object_pairs_hook=unique)
        reason = operations_result(folder, gate, record, review, facts["track"], raw)
        if reason:
            print(f"{facts['package']} · no rollout. {reason}")
            return 1
    if stopped(trust, review, facts):
        print(f"{facts['package']} · no rollout. Operations stopped this APK.")
        return 1
    if preflight:
        print(f"{facts['package']} · ready for reviewer signatures at {review['stage_percent']}% only")
        print("Review SHA-256", hashlib.sha256(raw).hexdigest())
        print("Current signatures not checked. No rollout authorized.")
        return 1
    print(f"Go for {facts['package']} at {review['stage_percent']}% only · {review['release_apk_sha256']}")
    return 0


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path)
    parser.add_argument("--trust", type=Path, help="independent directory with allowed_signers and apk-cert.sha256")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--show-hashes", action="store_true", help="print evidence_sha256 for review, exit 1")
    mode.add_argument("--monitor", action="store_true", help="require the current stage monitoring report")
    mode.add_argument("--preflight", action="store_true",
                      help="check a proposed Go before collecting its four signatures, never authorize")
    args = parser.parse_args()
    try:
        raise SystemExit(check(args.folder.resolve(), args.trust.resolve() if args.trust else None,
                               args.show_hashes, args.monitor, args.preflight))
    except (ValueError, TypeError, AttributeError, KeyError, OSError, csv.Error, BadZipFile, EOFError, tarfile.TarError,
            subprocess.CalledProcessError) as error:
        parser.exit(2, f"Invalid release review: {error}\n")
