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

POLICY = runpy.run_path(str(Path(__file__).with_name("check-release.py")))


def preview_facts(folder):
    review = json.loads((folder / "review.json").read_bytes(), object_pairs_hook=POLICY["unique"])
    facts = POLICY["check_build"](folder, review)
    if (review["decision"] != "Hold" or facts["modified_inputs"] or "preview" not in facts["version_name"]
            or review["release_apk_sha256"] or review["signer_sha256"] or (folder / "release.apk").exists()):
        raise ValueError("Use a clean, unsigned development preview on Hold")

    return facts


def validate_replacement(old, new):
    if (old["package"] != new["package"] or old["version_code"] > new["version_code"]
            or old["sha256"]["unsigned.apk"] == new["sha256"]["unsigned.apk"]):
        raise ValueError("Use distinct payloads for the same package in upgrade order")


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
            POLICY["check_apk"](root, identity, facts, trust)
            results.append((signed, facts))
        yield results


def exercise(folder):
    with signed_previews(folder) as previews:
        signed, facts = previews[0]
        work = signed.parent
        trust = work / "trust"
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
