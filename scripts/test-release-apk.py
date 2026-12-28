#!/usr/bin/env python3
"""Exercise M7 APK verification on temporary copies of clean, unsigned Hold previews."""
import argparse
from contextlib import contextmanager
import hashlib
import json
import os
from pathlib import Path
import runpy
import secrets
import shutil
import subprocess
import tempfile
from zipfile import ZipFile

POLICY = runpy.run_path(str(Path(__file__).with_name("check-release.py")))


def preview_facts(folder):
    review = json.loads((folder / "review.json").read_bytes(), object_pairs_hook=POLICY["unique"])
    facts = POLICY["check_build"](folder, review)
    if (review["decision"] != "Hold" or facts["modified_inputs"] or facts.get("reproduced") is not True
            or review["release_apk_sha256"] or review["signer_sha256"] or (folder / "release.apk").exists()):
        raise ValueError("Use a clean, unsigned development preview on Hold")

    return facts


def validate_replacement(old, new):
    if (old["package"] != new["package"] or old["version_code"] > new["version_code"]
            or old["sha256"]["unsigned.apk"] == new["sha256"]["unsigned.apk"]):
        raise ValueError("Use distinct payloads for the same package in upgrade order")


def verify_predecessor(root, facts):
    """Allow only the recorded Build 55 payload as the older half of a 55 → 56 test."""
    # The normal package auditor deliberately rejects previous version codes.
    # Use the trusted checkout's complete archived record, never code from the old packet.
    record = Path(__file__).resolve().parents[1] / "docs/evidence/build-55" / facts["track"] / "build.json"
    expected = json.loads(record.read_bytes(), object_pairs_hook=POLICY["unique"])
    unsigned, signed = root / "unsigned.apk", root / "release.apk"
    if (facts != expected or facts["version_code"] != 55
            or POLICY["digest"](unsigned) != expected["sha256"]["unsigned.apk"]):
        raise ValueError("Unexpected Build 55 predecessor")
    with ZipFile(unsigned) as original, ZipFile(signed) as copy:
        names = original.namelist()
        if (len(set(names)) != len(names) or sorted(names) != sorted(copy.namelist())
                or any(original.read(n) != copy.read(n) for n in names)):
            raise ValueError("Signed predecessor differs from Build 55")
    POLICY["verify_models"](signed, facts)
    subprocess.run(["zipalign", "-c", "-P", "16", "4", signed], check=True)


@contextmanager
def signed_previews(folder, previous=None):
    """Use one disposable key for a single installation or an in-place replacement trial."""
    inputs = [(folder, preview_facts(folder))]
    if previous is not None:
        old = preview_facts(previous)
        validate_replacement(old, inputs[0][1])
        inputs.insert(0, (previous, old))
    with tempfile.TemporaryDirectory(prefix="m7-apk-test-") as tmp:
        work = Path(tmp)
        # Generate a fresh test identity. No user keystore or release trust files are read.
        env = dict(os.environ, M7_FIXTURE_PASSWORD=secrets.token_hex(24))
        store = work / "fixture.p12"
        options = ["-keystore", store, "-storetype", "PKCS12", "-alias", "fixture",
                   "-storepass:env", "M7_FIXTURE_PASSWORD"]
        subprocess.run(["keytool", "-genkeypair", *options, "-keyalg", "RSA", "-keysize", "2048",
                        "-validity", "1", "-dname", "CN=M7 Disposable Test", "-noprompt"], env=env, check=True)
        certificate = subprocess.check_output(["keytool", "-exportcert", *options], env=env)
        pin = hashlib.sha256(certificate).hexdigest()
        results = []
        for i, (source, facts) in enumerate(inputs):
            root = work / str(i)
            trust = root / "trust"
            trust.mkdir(parents=True)
            unsigned = root / "unsigned.apk"
            signed = root / "release.apk"
            shutil.copyfile(source / "unsigned.apk", unsigned)
            if POLICY["digest"](unsigned) != facts["sha256"]["unsigned.apk"]:
                raise ValueError("Preview changed while copying")
            subprocess.run(["apksigner", "sign", "--ks", store, "--ks-key-alias", "fixture",
                            "--ks-pass", "env:M7_FIXTURE_PASSWORD", "--v1-signing-enabled", "false",
                            "--v4-signing-enabled", "false", "--out", signed, unsigned], env=env, check=True)
            identity = {"release_apk_sha256": POLICY["digest"](signed), "signer_sha256": pin}
            (trust / "apk-cert.sha256").write_text(pin)
            certs = POLICY["verify_certificate"](root, identity, trust)
            if i == 0 and len(inputs) == 2 and (facts["version_code"], inputs[1][1]["version_code"]) == (55, 56):
                verify_predecessor(root, facts)
            else:
                POLICY["verify_signed_payload"](root, facts)
            if "m7 disposable test" not in certs.lower():
                raise AssertionError("Expected disposable test signature")
            results.append((signed, facts))
        yield results


def exercise(folder):
    with signed_previews(folder) as previews:
        signed, facts = previews[0]
        work = signed.parent
        trust = work / "trust"
        try:
            POLICY["check_apk"](work, {"release_apk_sha256": POLICY["digest"](signed),
                                      "signer_sha256": (trust / "apk-cert.sha256").read_text()}, facts, trust)
        except ValueError as error:
            if "Disposable test certificate" not in str(error):
                raise
        else:
            raise AssertionError("Accepted a disposable production signer")
        # The real APK certificate must match even when the supplied record and pin agree.
        identity = {"release_apk_sha256": POLICY["digest"](signed), "signer_sha256": "0" * 64}
        pin_file = trust / "apk-cert.sha256"
        pin_file.write_text(identity["signer_sha256"])
        try:
            POLICY["check_apk"](work, identity, facts, trust)
        except ValueError as error:
            if str(error) != "Unexpected APK signer":
                raise
        else:
            raise AssertionError("Accepted the wrong APK certificate")
    print(f"{facts['track']}: disposable APK verified and wrong certificate rejected. Preview remains on Hold.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folders", type=Path, nargs="+")
    for candidate in parser.parse_args().folders:
        exercise(candidate)
