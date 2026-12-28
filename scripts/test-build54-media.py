#!/usr/bin/env python3
"""Exercise synthetic screenshot and speech files on a dedicated Build 54 Standard preview."""
import argparse
import json
from pathlib import Path
import re
import runpy
import subprocess

DEVICE = runpy.run_path(str(Path(__file__).with_name("test-build54-device.py")))
PACKAGE = DEVICE["BASE"]
require = DEVICE["require"]
digest = DEVICE["digest"]
SAMPLES = [
    ("ocr", "7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2",
     "fixture-eng.traineddata", "exerciseOcr", "true", "OcrPackTest", 1),
    ("tiny", "be07e048e1e599ad46341c8d2a135645097a538221678b7acdd1b1919c6e1b21",
     "fixture-speech", "exerciseSpeech", "Tiny", "AudioFileTest", 3),
]
CASES = {
    "ocr": ("4.1.0", {"otp_en_01"}),
    "tiny": ("1.9.5-dev-tiny", {"en_wav", "en_m4a", "control_wav", "hi_wav", "mr_wav", "hinglish_wav",
             "hi_advice_wav", "mr_advice_wav", "mixed_advice_wav", "mr_demand_wav", "mixed_demand_wav"}),
}


def observations(name, raw, count):
    version, cases = CASES[name]
    require(raw.splitlines().count(f"OK ({count} test{'s' if count != 1 else ''})") == 1, f"{name} tests failed")
    rows = re.findall(r"^([a-z0-9_]+),([\w.-]+),(DANGER|UNABLE|NO_CLEAR_WARNING|CAUTION),(\d+)$", raw, re.M)
    require(len(rows) == len(cases) and {r[0] for r in rows} == cases and all(r[1] == version for r in rows),
            f"Incomplete or unexpected {name} observations")
    return {label: dict(version=version, decision=decision, elapsed_ms=int(ms))
            for label, _, decision, ms in rows}


def media(device, args):
    folder = DEVICE["ROOT"] / "app/build/outputs/apk"
    apk = folder / "standard/debug/app-standard-debug.apk"
    tester = folder / "androidTest/standard/debug/app-standard-debug-androidTest.apk"
    require(device.installed(PACKAGE) == digest(apk) and device.installed(PACKAGE + ".test") == digest(tester),
            "Install the exact Standard app and test APKs first")
    record = dict(apk_sha256=digest(apk), test_sha256=digest(tester), fixtures={})
    for name, expected, fixture, flag, value, suite, count in SAMPLES:
        pack = getattr(args, name)
        require(digest(pack) == expected, f"Unexpected {name} pack")
        path = "cache/" + fixture
        device.shell("run-as", PACKAGE, "mkdir", "-p", "cache")
        device.shell("run-as", PACKAGE, "test", "!", "-e", path)
        try:
            with pack.open("rb") as stream:
                subprocess.run(["adb", *device.target, "shell", "-T", "run-as", PACKAGE,
                                "sh", "-c", f"'set -C; cat > {path}'"],
                               stdin=stream, check=True, timeout=180, capture_output=True)
            require(device.shell("run-as", PACKAGE, "sha256sum", path).split()[0] == expected,
                    f"Incorrect staged {name} pack")
            raw = device.instrument(PACKAGE, "-e", flag, value, "-e", "class", PACKAGE + ".media." + suite)
            record["fixtures"][name] = dict(pack_sha256=expected, tests=count,
                observations=observations(name, raw, count))
        finally:
            device.shell("run-as", PACKAGE, "rm", "-f", path)
            device.shell("run-as", PACKAGE, "test", "!", "-e", path)
    require(device.installed(PACKAGE) == record["apk_sha256"] and
            device.installed(PACKAGE + ".test") == record["test_sha256"], "Payload changed during media checks")
    return record


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    target = parser.add_mutually_exclusive_group(required=True)
    target.add_argument("--usb", action="store_true")
    target.add_argument("--emulator")
    parser.add_argument("--tiny", required=True, type=Path)
    parser.add_argument("--ocr", required=True, type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    try:
        require(not args.output.exists(), "Use a fresh report path")
        device = DEVICE["Lab"](args.emulator)
        report = device.preflight(args.emulator)
        report.pop("languages")
        report.update(media(device, args))
        with args.output.open("x") as out:
            print(json.dumps(report, indent=2), file=out)
        print("Verified one English screenshot and 11 synthetic speech files")
    except (OSError, ValueError, subprocess.SubprocessError) as error:
        parser.exit(1, f"Media check stopped: {error}\n")


if __name__ == "__main__":
    main()
