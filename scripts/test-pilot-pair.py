#!/usr/bin/env python3
"""Run a disposable WebRTC call on two microphone-disabled test emulators."""
import argparse
import concurrent.futures
from pathlib import Path
import re
import subprocess

ROOT = Path(__file__).resolve().parents[1]
PKG = "com.example.scamcallmonitor.pilot.device"
ART = ROOT / "app/build/deviceCalls/outputs/apk"


def run(serial, *args, data=None):
    return subprocess.check_output(["adb", "-s", serial, *args], timeout=80, input=data, text=True)


def install(serial):
    if run(serial, "shell", "getprop", "ro.hardware").strip() not in ("ranchu", "goldfish"):
        raise ValueError("Requires a test emulator")
    run(serial, "install", "-r", "-g", ART / "pilot/debug/app-pilot-debug.apk")
    run(serial, "install", "-r", "-t", ART / "androidTest/pilot/debug/app-pilot-debug-androidTest.apk")
    run(serial, "shell", "wm", "dismiss-keyguard")


def exercise(serial, code, mode):
    if not re.fullmatch("[AB][a-f0-9]{32}", code):
        raise ValueError("Pairing host failed to issue invitations")
    death = mode == "death" and code.startswith("A")
    if death:
        run(serial, "shell", f"run-as {PKG} sh -c 'if test -e cache/test-death; then rm cache/test-death; fi'")
    run(serial, "shell", f"run-as {PKG} sh -c 'cat >cache/test-invite'", data=code)
    result = run(serial, "shell", "am", "instrument", "-w", "-e", "paired", mode, "-e", "class",
                 "com.example.scamcallmonitor.PeerDeviceTest,com.example.scamcallmonitor.PreviewPrivacyTest",
                 PKG + ".test/androidx.test.runner.AndroidJUnitRunner")
    if death:
        if "Process crashed" not in result and "Process died" not in result:
            raise RuntimeError("Expected a stopped instrumentation process")
        result = run(serial, "shell", "am", "instrument", "-w", "-e", "class",
                     "com.example.scamcallmonitor.PeerRestartTest", PKG + ".test/androidx.test.runner.AndroidJUnitRunner")
    print(serial, result, flush=True)
    if ("OK (1 test)" if death else "OK (8 tests)") not in result:
        return False
    # Inspect only this instrumentation process. Never echo logs on failure.
    runners = run(serial, "logcat", "-d", "-v", "threadtime", "-s", "TestRunner:I")
    pids = re.findall(r"\s(\d+)\s+\d+ I TestRunner:\s+started: pairedEmulators\(", runners)
    if not pids:
        raise RuntimeError("Could not identify the test run for the log privacy check")
    messages = run(serial, "logcat", "-d", "--pid=" + pids[-1])
    private = r"ice (ufrag|parameters)|a=ice-|Bearer |[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}"
    if code in messages or re.search(private, messages, re.I):
        raise RuntimeError("Call credentials or identifiers found in app logs")
    return True


def main(serials, mode):
    if len(set(serials)) != 2 or len(serials) != 2 or not all(re.fullmatch("emulator-[0-9]+", s) for s in serials):
        raise SystemExit("Use two distinct disposable emulator serials")
    if (ROOT / "out/pilot-link/public/pilot-origin.txt").read_text() != "https://10.0.2.2:8643":
        raise SystemExit("Use the loopback pairing host for this test")
    with concurrent.futures.ThreadPoolExecutor(2) as pool:
        list(pool.map(install, serials))
        with subprocess.Popen(["node", "scripts/pilot-pair.mjs", "start"], cwd=ROOT,
                              stdout=subprocess.PIPE, text=True) as host:
            try:
                host.stdout.readline()
                codes = [host.stdout.readline().strip() for _ in serials]
                if not all(list(pool.map(exercise, serials, codes, [mode] * 2))):
                    raise SystemExit("Pair test failed")
            finally:
                host.terminate()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("serials", nargs=2)
    choice = parser.add_mutually_exclusive_group()
    choice.add_argument("--consent", action="store_const", dest="mode", const="consent",
                        help="Run synthetic audio checks and two independent votes with Tiny")
    choice.add_argument("--scenario", dest="mode", choices=[
        "transfer", "advice", "mute", "route", "background", "decline",
        "mismatch", "hindi", "marathi", "hinglish", "hold", "death"])
    args = parser.parse_args()
    main(args.serials, args.mode or "yes")
