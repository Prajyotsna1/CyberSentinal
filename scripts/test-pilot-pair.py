#!/usr/bin/env python3
"""Run a disposable WebRTC call on two microphone-disabled test emulators."""
import argparse
import concurrent.futures
import ipaddress
from pathlib import Path
import re
import subprocess
import time

ROOT = Path(__file__).resolve().parents[1]
PKG = "com.example.scamcallmonitor.pilot.device"
ART = ROOT / "app/build/deviceCalls/outputs/apk"
PEER = "com.example.scamcallmonitor.PeerDeviceTest"
PRIVACY = "com.example.scamcallmonitor.PreviewPrivacyTest"
RUNNER = PKG + ".test/androidx.test.runner.AndroidJUnitRunner"
LOCAL_AUDIO = f"{PEER}#syntheticCallDetectsOnlyAfterCalibration,{PEER}#syntheticRemotePhrasesWithTiny"


def run(serial, *args, data=None):
    return subprocess.check_output(["adb", "-s", serial, *args], timeout=80, input=data, text=True)


def install(serial, artifacts=ART):
    if run(serial, "shell", "getprop", "ro.hardware").strip() not in ("ranchu", "goldfish"):
        raise ValueError("Requires a test emulator")
    run(serial, "install", "-r", "-g", artifacts / "pilot/debug/app-pilot-debug.apk")
    run(serial, "install", "-r", "-t", artifacts / "androidTest/pilot/debug/app-pilot-debug-androidTest.apk")
    run(serial, "shell", "wm", "dismiss-keyguard")


def wifi(serial):
    # The emulator's cellular interface and the host alias can both work
    # while the Wi-Fi interface used by the other WebRTC peer is still down.
    output = run(serial, "shell", "ip -o -4 addr show dev wlan0 scope global 2>/dev/null || true")
    match = re.search(r"\binet ([0-9.]+/\d+)\b", output)
    return ipaddress.ip_interface(match[1]) if match else None


def ready(serial, peer):
    # Sample guest CPU time across two pings, one second apart. Keep boot
    # and post-install work out of the live decoder's two-second budget.
    result = run(serial, "shell", "head -1 /proc/stat; "
                 f"ping -I wlan0 -c 2 -W 1 {peer.ip} >/dev/null && head -1 /proc/stat || true")
    rows = [list(map(int, line.split()[1:9])) for line in result.splitlines() if line.startswith("cpu ")]
    if len(rows) != 2 or any(len(row) != 8 for row in rows):
        return False
    before, after = rows
    total = sum(after) - sum(before)
    idle = after[3] - before[3]
    return total > 0 and idle * 2 >= total


def wait_for_pair(serials, pool):
    # Gather host candidates only once the two guests can reach each other.
    # Never retry signaling, a consent vote or a failed call.
    deadline = time.monotonic() + 30
    while time.monotonic() < deadline:
        a, b = pool.map(wifi, serials)
        if a and b and a.ip != b.ip and a.network == b.network:
            ready_a, ready_b = pool.map(ready, serials, [b, a])
            if ready_a and ready_b:
                return
        time.sleep(.5)
    raise RuntimeError("Before pairing, both emulators need shared Wi-Fi, mutual reachability and 50% idle CPU")


def check_local_audio(serials):
    # These are independent real-time decodes. Running both in lockstep
    # contends for host CPU and can exhaust the unchanged two-second budget.
    for serial in serials:
        result = run(serial, "shell", "am", "instrument", "-w", "-e", "paired", "consent",
                     "-e", "class", LOCAL_AUDIO, RUNNER)
        print(serial, result, flush=True)
        if "OK (2 tests)" not in result:
            raise SystemExit(f"Local audio checks failed on {serial} before pairing")


def exercise(serial, code, mode, reverse=False):
    if not re.fullmatch(r"[AB][a-f0-9]{32}|A-DIRECT|CS1:[0-9a-zA-Z_.:-]{96,1196}", code):
        raise ValueError("Pairing host failed to issue invitations")
    death = mode == "death" and code.startswith("A")
    if death:
        run(serial, "shell", f"run-as {PKG} sh -c 'if test -e cache/test-death; then rm cache/test-death; fi'")
    run(serial, "shell", f"run-as {PKG} sh -c 'cat >cache/test-invite'", data=code)
    exclude = ["-e", "notClass", LOCAL_AUDIO] if mode == "consent" else []
    result = run(serial, "shell", "am", "instrument", "-w", "-e", "paired", mode,
                 "-e", "reverse", "yes" if reverse else "no", "-e", "class",
                 f"{PEER},{PRIVACY}", *exclude, RUNNER)
    if death:
        if "Process crashed" not in result and "Process died" not in result:
            raise RuntimeError("Expected a stopped instrumentation process")
        result = run(serial, "shell", "am", "instrument", "-w", "-e", "class",
                     "com.example.scamcallmonitor.PeerRestartTest", RUNNER)
    print(serial, result, flush=True)
    expected = "1 test" if death else ("6 tests" if mode == "consent" else "8 tests")
    if f"OK ({expected})" not in result:
        return False
    # Inspect only this instrumentation process. Never echo logs on failure.
    runners = run(serial, "logcat", "-d", "-v", "threadtime", "-s", "TestRunner:I")
    pids = re.findall(r"\s(\d+)\s+\d+ I TestRunner:\s+started: pairedEmulators\(", runners)
    if not pids:
        raise RuntimeError("Could not identify the test run for the log privacy check")
    messages = run(serial, "logcat", "-d", "--pid=" + pids[-1])
    private = r"ice (ufrag|parameters)|a=ice-|Bearer |[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}"
    if code in messages or "CS1:" in messages or re.search(private, messages, re.I):
        raise RuntimeError("Call credentials or identifiers found in app logs")
    for stage, duration in re.findall(r"FixtureTiming:\s+synthetic(Join|Calibration)Ms=(\d+)", messages):
        print(f"{serial} synthetic{stage}Ms={duration}", flush=True)
    if mode == "transfer" and (code.startswith("A") != reverse):
        timing = re.findall(r"FixtureTiming:\s+syntheticVisibleMs=(\d+)", messages)
        if len(timing) != 1 or not 0 <= int(timing[0]) <= 5000:
            raise RuntimeError("Expected one visible warning within five seconds")
        print(f"{serial} syntheticVisibleMs={timing[0]}", flush=True)
    return True


def main(serials, mode, rounds=1, both_directions=False, reverse=False, lan=False):
    if len(set(serials)) != 2 or len(serials) != 2 or not all(re.fullmatch("emulator-[0-9]+", s) for s in serials):
        raise SystemExit("Use two distinct disposable emulator serials")
    artifacts = ROOT / "app/build/lanCalls/outputs/apk" if lan else ART
    if not lan and (ROOT / "out/pilot-link/public/pilot-origin.txt").read_text() != "https://10.0.2.2:8643":
        raise SystemExit("Use the loopback pairing host for this test")
    if rounds < 1:
        raise SystemExit("Use at least one round")
    if reverse and mode not in ("consent", "transfer", "advice") and not mode.startswith("auto-"):
        raise SystemExit("Reverse roles applies to consent, transfer, advice and auto scenarios")
    with concurrent.futures.ThreadPoolExecutor(2) as pool:
        list(pool.map(install, serials, [artifacts] * 2))
        for index in range(1, rounds + 1):
            for pair in ([serials, serials[::-1]] if both_directions else [serials]):
                if mode == "consent":
                    wait_for_pair(pair, pool)
                    check_local_audio(pair)
                wait_for_pair(pair, pool)
                print(f"round={index} mode={mode} A={pair[0]} B={pair[1]} reverse={reverse}", flush=True)
                if lan:
                    if mode.startswith("auto-"):
                        raise SystemExit("Direct calls do not grant automatic disconnect trials")
                    clear = f"run-as {PKG} rm -f cache/direct-out"
                    run(pair[0], "shell", clear)
                    host = pool.submit(exercise, pair[0], "A-DIRECT", mode, reverse)
                    deadline = time.monotonic() + 30
                    while not host.done() and time.monotonic() < deadline:
                        ticket = run(pair[0], "shell", f"run-as {PKG} cat cache/direct-out 2>/dev/null || true").strip()
                        if ticket:
                            run(pair[0], "shell", clear)
                            guest = pool.submit(exercise, pair[1], ticket, mode, reverse)
                            if not all([host.result(), guest.result()]):
                                raise SystemExit("Direct call failed")
                            break
                        time.sleep(.2)
                    else:
                        host.result()
                        raise SystemExit("No invitation on the first emulator")
                    continue
                command = ["node", "scripts/pilot-pair.mjs", "start"]
                if mode.startswith("auto-"):
                    command.extend(["--trial", "shadow" if mode == "auto-shadow" else "disconnect",
                                    "B" if reverse else "A", "en", "speaker",
                                    str(artifacts / "pilot/debug/app-pilot-debug.apk")])
                with subprocess.Popen(command, cwd=ROOT,
                                      stdout=subprocess.PIPE, text=True) as host:
                    try:
                        host.stdout.readline()
                        codes = [host.stdout.readline().strip() for _ in pair]
                        if not all(list(pool.map(exercise, pair, codes, [mode] * 2, [reverse] * 2))):
                            raise SystemExit("Pair test failed")
                    finally:
                        host.terminate()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("serials", nargs=2)
    parser.add_argument("--lan", action="store_true",
                        help="Use the handset APK and phone QR pairing with the same two disposable emulators")
    parser.add_argument("--rounds", type=int, default=1, help="Fresh calls per direction, stopping on failure")
    parser.add_argument("--both-directions", action="store_true", help="Swap the two emulators each round")
    parser.add_argument("--reverse-roles", action="store_true",
                        help="B votes first and receives A's example. Calibration still begins with A.")
    choice = parser.add_mutually_exclusive_group()
    choice.add_argument("--consent", action="store_const", dest="mode", const="consent",
                        help="Run synthetic audio checks and two independent votes with Tiny")
    choice.add_argument("--scenario", dest="mode", choices=[
        "transfer", "advice", "retry", "mute", "route", "background", "decline",
        "auto-end", "auto-keep", "auto-stop", "auto-shadow", "auto-advice", "auto-overlap",
        "mismatch", "hindi", "marathi", "hinglish", "hold", "death"])
    args = parser.parse_args()
    main(args.serials, args.mode or "yes", args.rounds, args.both_directions, args.reverse_roles, args.lan)
