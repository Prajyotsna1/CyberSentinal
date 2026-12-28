#!/usr/bin/env python3
"""Run the on-device Guard and Standard speech regressions with synthetic inputs only."""
import argparse
from contextlib import contextmanager
import io
import json
from pathlib import Path
import re
import runpy
import subprocess
import wave
from zipfile import ZipFile

HERE = Path(__file__).resolve().parent
MEDIA = runpy.run_path(str(HERE / "test-build54-media.py"))
DEVICE = MEDIA["DEVICE"]
BENCH = runpy.run_path(str(HERE / "benchmark-live.py"))
BASE = DEVICE["BASE"]
GUARD = BASE + ".guard"
APK = DEVICE["ROOT"] / "app/build/outputs/apk"
TINY = next(row[1] for row in MEDIA["SAMPLES"] if row[0] == "tiny")
digest, require = DEVICE["digest"], DEVICE["require"]


def timings(observations, tester):
    """Measure against the actual packaged WAV durations and the pinned AAC source."""
    files = ["en-16.wav", "en.m4a", "control-16.wav", "hi-16.wav", "mr-16.wav", "hinglish-16.wav",
             "hi-advice.wav", "mr-advice.wav", "mixed-advice.wav", "mr-demand.wav", "mixed-demand.wav"]
    controls = {"control_wav", "hi_advice_wav", "mr_advice_wav", "mixed_advice_wav"}
    result = {}
    with ZipFile(tester) as archive:
        for name in files:
            clip = archive.read("assets/audio/" + name)
            src = DEVICE["ROOT"] / "app/src/androidTest/assets/audio" / name
            require(clip == src.read_bytes(), "Test audio differs from source")
            if name.endswith(".wav"):
                with wave.open(io.BytesIO(clip)) as audio:
                    duration = 1000 * audio.getnframes() / audio.getframerate()
            else:
                # Stereo AAC fixture, 4.42027 s of audio after encoder priming and padding.
                require(digest(src) == "602cca8a5898a34d936bae9eb64920887544928921b917a608af47edf2bd3e44",
                        "Re-measure the changed AAC input")
                duration = 4420.27
            key = name.replace("-16", "").replace("-", "_").replace(".", "_")
            row = observations[key]
            expected = "NO_CLEAR_WARNING" if key in controls else "DANGER"
            require(row.get("decision") == expected, f"Unexpected speech decision for {key}")
            ms = row["elapsed_ms"]
            require(type(ms) is int and ms > 0, "Invalid file timing")
            result[key] = dict(clip_ms=round(duration, 2), ratio=round(ms/duration, 4),
                               under_target=ms < .8 * duration, **row)
    require(set(result) == set(observations), "Unexpected audio fixtures")
    return result


def queue_results(raw):
    require(raw.splitlines().count("OK (1 test)") == 1, "Speech queue test failed")
    rows = re.findall(r"^queue,(\w+),(\d+),(\d+)$", raw, re.M)
    require([r[0] for r in rows] == ["en", "control"] and
            all(0 < int(ms) < BENCH["DEADLINE_MS"] and 1 <= int(depth) <= 20 for _, ms, depth in rows),
            "Missing or invalid queue observation")
    return {name: dict(endpoint_to_drain_ms=int(ms), max_queued_blocks=int(depth))
            for name, ms, depth in rows}


@contextmanager
def model(dev, tiny):
    """Make the test model visible only after verification, without replacing any installed file."""
    require(digest(tiny) == TINY, "Wrong Tiny model")
    def shell(*args):
        return dev.shell("run-as", GUARD, *args)
    folder = "no_backup/speech"
    path = folder + "/model"
    shell("mkdir", "-p", folder)
    shell("test", "!", "-e", path)
    stage = shell("mktemp", folder + "/test55.XXXXXXXX")
    require(re.fullmatch(r"no_backup/speech/test55\.[A-Za-z0-9]{8}", stage), "Unexpected temporary path")
    try:
        with tiny.open("rb") as stream:
            subprocess.run(["adb", *dev.target, "shell", "-T", "run-as", GUARD, "sh", "-c",
                            f"'cat > {stage}'"], stdin=stream, check=True, timeout=180, capture_output=True)
        require(shell("sha256sum", stage).split()[0] == TINY, "Fixture transfer failed")
        # Android app sandboxes can disallow hard links. A no-clobber rename
        # in the same directory preserves the verified inode.
        inode = shell("stat", "-c", "%i", stage)
        require(inode.isdigit(), "Missing fixture identity")
        shell("mv", "-n", stage, path)
        shell("test", "!", "-e", stage)
        try:
            require(shell("stat", "-c", "%i", path) == inode, "Unexpected speech slot")
            yield
        finally:
            shell("sh", "-c", f"'test $(stat -c %i {path}) = {inode} && rm {path}'")
    finally:
        shell("rm", "-f", stage)


def guard(dev, tiny):
    apk = APK / "guard/debug/app-guard-debug.apk"
    tester = APK / "androidTest/guard/debug/app-guard-debug-androidTest.apk"
    def verify():
        require(dev.installed(GUARD) == digest(apk) and dev.installed(GUARD + ".test") == digest(tester),
                "Install the exact Guard app and test APKs first")
    verify()
    def exercise(method, key, value):
        return dev.instrument(GUARD, "-e", key, value, "-e", "class", BASE + ".LiveSpeechTest#" + method)
    with model(dev, tiny):
        result = BENCH["summarize"](exercise("benchmark", "liveBenchmark", "20"), 20, "paired")
        require(exercise("loadOnceInvalidationAndCancellation", "liveLifecycle", "yes").splitlines()
                .count("OK (1 test)") == 1, "Reader lifecycle failed")
        result["queue"] = queue_results(exercise("realtimeQueue", "liveQueue", "yes"))
    verify()
    return dict(**result, lifecycle="pass", apk_sha256=digest(apk), test_sha256=digest(tester),
                pack_sha256=TINY, fixture="synthetic")


def run(args):
    dev = DEVICE["Lab"](args.emulator)
    report = dev.preflight(args.emulator)
    if args.path == "guard":
        report.update(guard(dev, args.tiny))
        passed = not (report["call"]["deadline_misses"] or report["long_deadline_misses"])
    else:
        require(args.ocr, "Supply the English OCR fixture")
        report.update(MEDIA["media"](dev, args))
        tester = APK / "androidTest/standard/debug/app-standard-debug-androidTest.apk"
        report["timings"] = timings(report["fixtures"]["tiny"]["observations"], tester)
        passed = all(r["under_target"] for r in report["timings"].values())
    report["timing_passed"] = passed
    with args.output.open("x") as out:
        print(json.dumps(report, indent=2), file=out)
    require(passed, "Speech timing missed its target, see the report")
    print(args.path, "synthetic speech and timing checks passed")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    target = parser.add_mutually_exclusive_group(required=True)
    target.add_argument("--usb", action="store_true")
    target.add_argument("--emulator")
    parser.add_argument("--tiny", required=True, type=Path)
    parser.add_argument("--ocr", type=Path)
    parser.add_argument("path", choices=["guard", "standard"])
    parser.add_argument("output", type=Path)
    options = parser.parse_args()
    try:
        require(not options.output.exists(), "Use a fresh report path")
        run(options)
    except (OSError, ValueError, subprocess.SubprocessError) as error:
        parser.exit(1, f"Speech check stopped: {error}\n")
