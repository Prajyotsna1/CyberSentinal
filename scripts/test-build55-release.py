#!/usr/bin/env python3
"""Exercise the full offline suite against debug-signed release payloads on a dedicated USB phone."""
import argparse
from contextlib import contextmanager
import json
from pathlib import Path
import re
import runpy
import shutil
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
SPEECH = runpy.run_path(str(HERE / "test-build55-speech.py"))
DEVICE, MEDIA = SPEECH["DEVICE"], SPEECH["MEDIA"]
POLICY = runpy.run_path(str(HERE / "check-release.py"))
BASE, APK = SPEECH["BASE"], SPEECH["APK"]
require, digest = DEVICE["require"], DEVICE["digest"]


def debug_signer(path):
    certs = subprocess.check_output(["apksigner", "verify", "--print-certs", path], text=True)
    pins = re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([a-f0-9]{64})$", certs, re.M)
    require(len(pins) == 1 and "android debug" in certs.lower(), "Expected the local Android debug key")
    return pins[0]


@contextmanager
def fixtures(dev, package, args):
    """Stage in the debug app's cache before replacement. Verify again before cleanup."""
    staged = []
    try:
        for name, expected, fixture, *_ in MEDIA["SAMPLES"]:
            path = "cache/" + fixture
            source = getattr(args, name)
            require(digest(source) == expected, "Unexpected test pack")
            dev.shell("run-as", package, "mkdir", "-p", "cache")
            dev.shell("run-as", package, "test", "!", "-e", path)
            with source.open("rb") as data:
                subprocess.run(["adb", *dev.target, "shell", "-T", "run-as", package, "sh", "-c",
                                f"'set -C; cat > {path}'"], stdin=data, check=True, timeout=180)
            require(dev.shell("run-as", package, "sha256sum", path).split()[0] == expected, "Bad fixture copy")
            staged.append((path, expected))
        yield
    finally:
        for path, expected in staged:
            found = dev.shell("run-as", package, "sh", "-c", f"'if test -e {path}; then sha256sum {path}; fi'")
            if found:
                require(found.split()[0] == expected, "Refusing to remove a changed test fixture")
                dev.shell("run-as", package, "rm", path)
            dev.shell("run-as", package, "test", "!", "-e", path)


def exercise(dev, package, track, tester):
    result = {"help": dev.cold_help(package, 10)}
    print(track, "cold Help", result["help"], flush=True)
    cases = DEVICE["CHECKS"]["suite"](track)
    result["by_class"] = DEVICE["run_result"](dev.instrument(package, "-r"), cases)
    result["passed"] = sum(result["by_class"].values())
    print(track, result["passed"], "offline checks passed", flush=True)
    for name, expected, _, flag, value, suite, count in MEDIA["SAMPLES"]:
        raw = dev.instrument(package, "-e", flag, value, "-e", "class", BASE + ".media." + suite)
        rows = MEDIA["observations"](name, raw, count)
        result[name] = dict(pack_sha256=expected, tests=count, observations=rows)
    result["timings"] = SPEECH["timings"](result["tiny"]["observations"], tester)
    return result


def sign_copy(unsigned, folder, pin, expected):
    folder.mkdir()
    signed = folder / "release.apk"
    copy = folder / "unsigned.apk"
    shutil.copyfile(unsigned, copy)
    require(digest(copy) == expected, "Changed unsigned APK")
    subprocess.run(["apksigner", "sign", "--ks", Path.home() / ".android/debug.keystore",
                    "--ks-key-alias", "androiddebugkey", "--ks-pass", "pass:android",
                    "--v1-signing-enabled", "false", "--v4-signing-enabled", "false",
                    "--out", signed, copy], check=True)
    require(pin == debug_signer(signed), "Unexpected test signer")
    return signed


def predecessor(root, track, package, pin, folder):
    # Pin both the installed preview and the previous unshrunk release to the archived record.
    import csv
    evidence = DEVICE["ROOT"] / "docs/evidence"
    with (evidence / "build-55-device-checks.csv").open() as file:
        rows = [row for row in csv.DictReader(file) if row["preview"] == track]
    preview = root / "artifacts" / f"CyberSentinel-55-{track}.apk"
    require({digest(preview)} == {r["apk_sha256"] for r in rows if r["exercise"] == "D1 replacement"}
            and debug_signer(preview) == pin, "Unexpected Build 55 preview")
    old = root / "reviews" / track / "unsigned.apk"
    record = json.loads((evidence / "build-55" / track / "build.json").read_bytes())
    require(record["package"] == package and record["version_code"] == 55, "Wrong predecessor package")
    signed = sign_copy(old, folder, pin, record["sha256"]["unsigned.apk"])
    require({digest(signed)} == {r["apk_sha256"] for r in rows if r["exercise"] ==
                                "Release payload with test signature"}, "Unexpected Build 55 release")
    return preview, signed


def trial(args):
    review = json.loads(POLICY["packet_path"](args.folder, "review.json").read_bytes(),
                        object_pairs_hook=POLICY["unique"])
    facts = POLICY["check_build"](args.folder, review)
    require(review["decision"] == "Hold" and review["release_apk_sha256"] is None and
            not facts["modified_inputs"] and facts["reproduced"] is True and facts["version_code"] == 56,
            "Expected a clean unsigned Build 56 candidate on Hold")
    track, package = facts["track"], facts["package"]
    debug = APK / track / "debug" / f"app-{track}-debug.apk"
    tester = APK / "androidTest" / track / "debug" / f"app-{track}-debug-androidTest.apk"
    pin = debug_signer(debug)
    require(pin == debug_signer(tester), "Unexpected instrumentation signer")
    DEVICE["PACKAGES"]["inspect"](debug, track, True)
    dev = DEVICE["Lab"](None)
    result = dev.preflight(None)
    debug_sha, test_sha = digest(debug), digest(tester)
    with tempfile.TemporaryDirectory(prefix="cs-usb-") as temp:
        unsigned = args.folder / "unsigned.apk"
        signed = sign_copy(unsigned, Path(temp) / "new", pin, facts["sha256"]["unsigned.apk"])
        POLICY["verify_signed_payload"](signed.parent, facts)
        signed_sha = digest(signed)
        result.update(package=package, scope="USB development signing only", debug_sha256=debug_sha,
                      test_sha256=test_sha, unsigned_sha256=facts["sha256"]["unsigned.apk"],
                      apk_sha256=signed_sha, apk_bytes=signed.stat().st_size)
        start, old = debug, None
        if args.upgrade_from:
            start, old = predecessor(args.upgrade_from, track, package, pin, Path(temp) / "old")
            require(old.stat().st_size > signed.stat().st_size, "No size reduction")
            result.update(upgraded_from=55, previous_sha256=digest(old), previous_bytes=old.stat().st_size)
        start_sha = digest(start)
        require(dev.installed(package) == start_sha, "Unrecognized starting APK")
        if old:
            require(dev.installed(package + ".test") is None, "Test slot occupied")
            dev.install(tester, package + ".test", testing=True)
        def check(expected):
            require(dev.installed(package) == expected and dev.installed(package + ".test") == test_sha,
                    "Unexpected app or instrumentation APK")
        check(start_sha)
        with fixtures(dev, package, args):
            try:
                check(start_sha)
                if old:
                    dev.install(old, package, replace=True)
                    dev.upgrade(package, "before")
                    check(result["previous_sha256"])
                dev.install(signed, package, replace=True)
                if old:
                    dev.upgrade(package, "after")
                    result["history_preserved_and_deleted"] = True
                    print(track, "55 to 56 release upgrade passed", flush=True)
                result.update(exercise(dev, package, track, tester))
                check(signed_sha)
            finally:
                current = dev.installed(package)
                if current == signed_sha:
                    require(digest(debug) == debug_sha, "Preview changed before restoration")
                    dev.install(debug, package, replace=True)
                elif old and current == result["previous_sha256"]:
                    require(digest(start) == start_sha, "Predecessor changed before restoration")
                    dev.install(start, package, replace=True)
        check(debug_sha)
        result["preview_restored"] = True
        # run-as is intentionally unavailable on the release. Scan the same UID and private
        # directories immediately after replacing it with the matching debug build.
        result["privacy"] = dev.privacy(package)
        if args.save_apk:
            with args.save_apk.open("xb") as output:
                output.write(signed.read_bytes())
            require(digest(args.save_apk) == signed_sha, "Saved payload changed")
    result["timing_passed"] = result["help"]["p95_ms"] <= 2000 and all(
        row["under_target"] for row in result["timings"].values())
    with args.output.open("x") as report:
        print(json.dumps(result, indent=2), file=report)
    require(result["timing_passed"], "Release trial missed timing, see report")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--usb", required=True, action="store_true")
    parser.add_argument("--tiny", type=Path, required=True)
    parser.add_argument("--ocr", type=Path, required=True)
    parser.add_argument("--upgrade-from", type=Path, help="Build 55 directory with previews and review packets")
    parser.add_argument("--save-apk", type=Path, help="New private path for the debug-signed release")
    parser.add_argument("folder", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    require(not args.output.exists() and not (args.save_apk and args.save_apk.exists()), "Use fresh output paths")
    trial(args)
    print("Release payload exercised and Build 56 debug preview installed.")
