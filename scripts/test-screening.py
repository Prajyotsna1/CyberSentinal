#!/usr/bin/env python3
"""Exercise Android Telecom with synthetic inbound calls on a disposable API 36 AVD.

Configure the two fictitious number rules in docs/M0_M1.md before running.
The emulator console never dials a real phone. No role or app settings are changed.
"""
import argparse
from datetime import datetime
import re
import subprocess
import time

PACKAGE = "com.example.scamcallmonitor.connected"
CASES = [
    ("blocked", "+16505550123", "Reject"),
    ("allowed", "+16505550124", "Allow"),
    ("unlisted", "+16505550125", "Allow")
]


def adb(*args):
    return subprocess.check_output(["adb", "-s", serial, *args], text=True, timeout=15).strip()


def events():
    # Discard unrelated Telecom output. Retain only timestamps and app decisions.
    data = adb("shell", "dumpsys telecom | grep -E 'SCREENING_BOUND|SCREENING_COMPLETED' || true")
    start = None
    found = {}
    for line in data.splitlines():
        if PACKAGE + "/" not in line:
            continue
        match = re.search(r"(\d\d:\d\d:\d\d\.\d+) - SCREENING_(BOUND|COMPLETED)", line)
        if not match:
            continue
        at = datetime.strptime(match[1], "%H:%M:%S.%f")
        if match[2] == "BOUND":
            start = at
        elif start is not None:
            outcome = re.search(r"\[(Allow|Reject),", line)
            if outcome:
                found[(start, at)] = outcome[1]
            start = None
    return found


def check(index, case):
    label, number, expected = case
    before = events()
    if adb("emu", "gsm", "list") != "OK":
        raise SystemExit("Use an idle disposable emulator.")
    try:
        if adb("emu", "gsm", "call", number) != "OK":
            raise SystemExit("Emulator did not accept the synthetic incoming call.")
        until = time.monotonic() + 8
        while time.monotonic() < until:
            time.sleep(.35)
            after = events()
            fresh = after.keys() - before.keys()
            if fresh:
                if len(fresh) != 1:
                    raise SystemExit("Ambiguous screening events.")
                start, end = fresh.pop()
                elapsed = round((end - start).total_seconds() * 1000)
                actual = after[(start, end)]
                print(f"{index},{label},{expected},{actual},{elapsed}", flush=True)
                if expected != actual or not 0 <= elapsed < 2000:
                    raise SystemExit("Incorrect decision or missed local deadline.")
                return
        raise SystemExit("No new screening decision. Check the role, telephony and emulator logs.")
    finally:
        subprocess.run(["adb", "-s", serial, "emu", "gsm", "cancel", number],
                       stdout=subprocess.DEVNULL, timeout=10)
        time.sleep(1)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("serial")
    parser.add_argument("--guard", action="store_true", help="Check the combined Guard dialler and screener")
    parser.add_argument("--calls", type=int, default=3)
    parser.add_argument("--rejection-off", action="store_true",
                        help="expect even the blocked fixture to ring when rejection is disabled")
    options = parser.parse_args()
    serial = options.serial
    if options.guard:
        PACKAGE = "com.example.scamcallmonitor.guard"
    if not re.fullmatch(r"emulator-[0-9]+", serial) or adb("shell", "getprop ro.kernel.qemu") != "1":
        parser.error("A local Android emulator is required.")
    if not 1 <= options.calls <= 50:
        parser.error("Use 1 to 50 synthetic calls.")
    if adb("shell", "cmd role get-role-holders android.app.role.CALL_SCREENING") != PACKAGE:
        parser.error("Select the requested CyberSentinel build as the emulator screening app first.")
    print("trial,fixture,expected,actual,bound_to_decision_ms", flush=True)
    for trial in range(options.calls):
        label, number, expected = CASES[trial % len(CASES)]
        check(trial + 1, (label, number, "Allow" if options.rejection_off else expected))
