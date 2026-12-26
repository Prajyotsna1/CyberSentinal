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


@contextmanager
def signed_preview(folder):
    """Keep the test key private and limit the signed copy to one test run."""
    review = json.loads((folder / "review.json").read_bytes(), object_pairs_hook=POLICY["unique"])
    facts = POLICY["check_build"](folder, review)
    if (review["decision"] != "Hold" or facts["modified_inputs"] or "preview" not in facts["version_name"]
            or review["release_apk_sha256"] or review["signer_sha256"] or (folder / "release.apk").exists()):
        raise ValueError("Use a clean, unsigned development preview on Hold")

    with tempfile.TemporaryDirectory(prefix="m7-apk-test-") as tmp:
        work = Path(tmp)
        trust = work / "trust"
        trust.mkdir()
        unsigned = work / "unsigned.apk"
        signed = work / "release.apk"
        shutil.copyfile(folder / "unsigned.apk", unsigned)
        if POLICY["digest"](unsigned) != facts["sha256"]["unsigned.apk"]:
            raise ValueError("Preview changed while copying")

        # Generate a fresh test identity. No user keystore or release trust files are read.
        env = dict(os.environ, M7_FIXTURE_PASSWORD=secrets.token_hex(24))
        store = work / "fixture.p12"
        options = ["-keystore", store, "-storetype", "PKCS12", "-alias", "fixture",
                   "-storepass:env", "M7_FIXTURE_PASSWORD"]
        subprocess.run(["keytool", "-genkeypair", *options, "-keyalg", "RSA", "-keysize", "2048",
                        "-validity", "1", "-dname", "CN=M7 Disposable Test", "-noprompt"], env=env, check=True)
        certificate = subprocess.check_output(["keytool", "-exportcert", *options], env=env)
        pin = hashlib.sha256(certificate).hexdigest()
        subprocess.run(["apksigner", "sign", "--ks", store, "--ks-key-alias", "fixture",
                        "--ks-pass", "env:M7_FIXTURE_PASSWORD", "--v1-signing-enabled", "false",
                        "--v4-signing-enabled", "false", "--out", signed, unsigned], env=env, check=True)
        identity = {"release_apk_sha256": POLICY["digest"](signed), "signer_sha256": pin}
        pin_file = trust / "apk-cert.sha256"
        pin_file.write_text(pin)
        POLICY["check_apk"](work, identity, facts, trust)

        yield signed, facts


def exercise(folder):
    with signed_preview(folder) as (signed, facts):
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
