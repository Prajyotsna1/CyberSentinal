#!/usr/bin/env python3
"""Bind an approved APK signature to a Hold draft, or stage one authorized direct-APK delivery."""
import argparse
import csv
import hashlib
import json
import os
from pathlib import Path
import re
import runpy
import shutil
import subprocess
import sys
import tarfile
import tempfile
from zipfile import BadZipFile

POLICY = runpy.run_path(str(Path(__file__).with_name("check-release.py")))
require = POLICY["require"]
digest = POLICY["digest"]


def check_paths(folder, output, trust):
    POLICY["verify_directory"](folder, trust)
    POLICY["verify_directory"](output, trust)
    require(not output.exists() and not output.is_symlink() and not output.is_relative_to(folder),
            "Use a new output directory outside the review")


def read_review(folder):
    raw = POLICY["packet_path"](folder, "review.json").read_bytes()
    return raw, json.loads(raw, object_pairs_hook=POLICY["unique"])


def sign(work, keystore, alias, trust):
    # Pass only the environment variable names to the signing tools.
    require(alias and os.environ.get("CS_STORE_PASSWORD"), "Supply an alias and CS_STORE_PASSWORD")
    require(keystore.is_file() and not keystore.is_symlink(), "Missing or linked keystore")
    pin = (trust / "apk-cert.sha256").read_text().strip()
    cert = subprocess.check_output(["keytool", "-exportcert", "-keystore", keystore,
                                    "-alias", alias, "-storepass:env", "CS_STORE_PASSWORD"])
    require(hashlib.sha256(cert).hexdigest() == pin, "Signing key differs from the independent pin")
    options = ["--key-pass", "env:CS_KEY_PASSWORD"] if os.environ.get("CS_KEY_PASSWORD") else []
    subprocess.run(["apksigner", "sign", "--ks", keystore, "--ks-key-alias", alias,
                    "--ks-pass", "env:CS_STORE_PASSWORD", *options, "--v1-signing-enabled", "false",
                    "--v4-signing-enabled", "false", "--out", work / "release.apk", work / "unsigned.apk"],
                   check=True)


def bind(folder, output, trust, expected, signed=None, keystore=None, alias=None):
    """Only a new packet is populated. No approvals or submitted evidence are carried over."""
    check_paths(folder, output, trust)
    raw, review = read_review(folder)
    facts = POLICY["check_build"](folder, review)
    draft = POLICY["draft"](facts, review["build_sha256"])
    draft["date"] = review["date"]
    require(review == draft and not (folder / "release.apk").exists(), "Expected the initial unsigned Hold draft")
    require(not facts["modified_inputs"] and facts.get("reproduced") is True and
            "preview" not in facts["version_name"].lower(), "Require a reproducible release build")
    require(expected == facts["sha256"]["unsigned.apk"], "Unexpected unsigned APK")
    require(not POLICY["stopped"](trust, review, facts), "Operations stopped this build")
    with tempfile.TemporaryDirectory(dir=output.parent, prefix=".sign-") as temp:
        work = Path(temp)
        for name in (*POLICY["FILES"], "build.json"):
            shutil.copyfile(POLICY["packet_path"](folder, name), work / name)
        POLICY["check_build"](work, review)
        POLICY["verify_models"](work / "unsigned.apk", facts)
        if signed is not None:
            require(not signed.is_symlink() and signed.is_file(), "Use a regular signed APK")
            shutil.copyfile(signed, work / "release.apk")
        else:
            require(keystore is not None and not keystore.resolve().is_relative_to(folder),
                    "Keep the approved keystore outside the packet")
            sign(work, keystore, alias, trust)
        review.update(release_apk_sha256=digest(work / "release.apk"),
                      signer_sha256=(trust / "apk-cert.sha256").read_text().strip())
        POLICY["check_apk"](work, review, facts, trust)
        require(not POLICY["stopped"](trust, review, facts), "Operations stopped this APK")
        require(raw == read_review(folder)[0], "Draft changed while signing")
        (work / "review.json").write_text(json.dumps(review, ensure_ascii=False, indent=2) + "\n")
        (work / "evidence").mkdir()
        (work / "templates").mkdir()
        track = facts["track"]
        fields = POLICY["DEVICE_FIELDS"] + (POLICY["CALL_FIELDS"] if track == "connected" else [])
        (work / "evidence/devices.csv").write_text(",".join(fields) + "\n")
        template = POLICY["QUALIFICATION"]["template"](facts, POLICY["written_reports"](track))
        for gate in ["qualification", "rollback", *(f"stage-{n}" for n in POLICY["STAGES"])]:
            data = template if gate == "qualification" else POLICY["operations_template"](track, gate)
            data["apk_sha256"] = review["release_apk_sha256"]
            (work / "templates" / (gate + ".json")).write_text(json.dumps(data, indent=2) + "\n")
        work.rename(output)
    print("Verified signed APK. New decision remains Hold.", review["release_apk_sha256"])


def cohort(package, apk_hash, token):
    # Random, stable per-installation values come from the distribution operator.
    # Never use a phone number, device identifier or account. No token goes into the receipt.
    require(re.fullmatch("[0-9a-f]{32}", token), "Expected a random 128-bit installation token on stdin")
    seed = f"{package}/{apk_hash}/{token}".encode("ascii")
    return int.from_bytes(hashlib.sha256(seed).digest()[:8], "big") % 100


def stage(folder, output, trust, percent, token):
    check_paths(folder, output, trust)
    raw, review = read_review(folder)
    require(review["decision"] == "Go" and percent in POLICY["STAGES"] and
            review["stage_percent"] == percent, "Missing Go for the requested stage")
    require(POLICY["check"](folder, trust) == 0, "Release check withheld delivery")
    require(read_review(folder)[0] == raw, "Approval changed during verification")
    package = review["scope"]["package"]
    apk = review["release_apk_sha256"]
    require(cohort(package, apk, token) < percent, "Outside the approved cohort")
    with tempfile.TemporaryDirectory(dir=output.parent, prefix=".stage-") as temp:
        work = Path(temp)
        shutil.copyfile(POLICY["packet_path"](folder, "release.apk"), work / "release.apk")
        require(digest(work / "release.apk") == apk, "APK changed during staging")
        receipt = dict(package=package, apk_sha256=apk, stage_percent=percent,
                       approval_sha256=hashlib.sha256(raw).hexdigest(), signer_sha256=review["signer_sha256"])
        (work / "receipt.json").write_text(json.dumps(receipt, indent=2) + "\n")
        # Recheck live operational stops, monitoring and signatures before exposing the copy.
        require(POLICY["check"](folder, trust) == 0 and read_review(folder)[0] == raw,
                "Authorization changed during staging")
        work.rename(output)
    print("Staged a local copy for one installation. No upload performed.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    actions = parser.add_subparsers(dest="action", required=True)
    signing = actions.add_parser("bind")
    key = signing.add_mutually_exclusive_group(required=True)
    key.add_argument("--signed-apk", type=Path)
    key.add_argument("--keystore", type=Path)
    signing.add_argument("--alias")
    signing.add_argument("--unsigned-sha256", required=True)
    staging = actions.add_parser("stage", help="Read one installation token from stdin")
    staging.add_argument("--percent", required=True, type=int, choices=POLICY["STAGES"])
    for action in [signing, staging]:
        action.add_argument("folder", type=Path)
        action.add_argument("output", type=Path)
        action.add_argument("--trust", required=True, type=Path)
    args = parser.parse_args()
    try:
        require(not args.output.is_symlink(), "Linked output path")
        paths = args.folder.resolve(), args.output.resolve(), args.trust.resolve()
        if args.action == "bind":
            bind(*paths, args.unsigned_sha256, args.signed_apk, args.keystore, args.alias)
        else:
            stage(*paths, args.percent, sys.stdin.readline(35).rstrip("\r\n"))
    except (ValueError, TypeError, AttributeError, KeyError, OSError, csv.Error, BadZipFile, EOFError,
            tarfile.TarError, subprocess.CalledProcessError) as error:
        parser.exit(2, f"Delivery blocked: {error}\n")


if __name__ == "__main__":
    main()
