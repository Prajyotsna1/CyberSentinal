#!/usr/bin/env python3
"""Test the real Phone service on a disposable AVD. Boot Android 16 with scripts/phone_emulator.py."""
import argparse
from pathlib import Path
import re
import subprocess
import time

ROOT = Path(__file__).resolve().parents[1]
APK = ROOT / "app/build/deviceCalls/outputs/apk"
PHONE = "com.example.scamcallmonitor.phone.device"
ROLE = "android.app.role.DIALER"
LINES = {"incoming": "5550101", "waiting": None, "conference": None, "lock": None, "decline": "5550103"}


def main(serial, fixture_first=False, stress=False):
    if not re.fullmatch("emulator-[0-9]+", serial):
        raise SystemExit("Expected a disposable emulator serial")
    adb = ["adb", "-s", serial]

    def run(*args):
        return subprocess.check_output(adb + list(args), text=True, timeout=90).strip()

    def role(*args):
        if args[0] == "get-role-holders":
            return run("shell", "telecom", "get-default-dialer")
        return run("shell", "cmd", "role", args[0], ROLE, *args[1:])

    if run("shell", "getprop", "ro.hardware") not in ("ranchu", "goldfish") or \
            not run("emu", "avd", "name").splitlines()[0].startswith("M47_"):
        raise SystemExit("Use a disposable M47_ test AVD")
    def mobile_state():
        return run("shell", "dumpsys telephony.registry | grep 'mCallState=' | head -1")

    if run("emu", "gsm", "list") != "OK" or mobile_state() != "mCallState=0":
        raise SystemExit("Emulator modem is busy")
    lines = LINES.copy()
    if fixture_first:
        lines["incoming"] = None
    if stress:
        # Reuse the synthetic address to test identity across a remote release.
        lines.update({"stress": "5550105", "remote-end": None, "replacement": "5550105"})
    source = "fixture" if fixture_first else "gsm"
    print(f"Phone swap on {serial}, API {run('shell', 'getprop', 'ro.build.version.sdk')}, "
          f"first line {source}, waiting line fixture, stress {stress}", flush=True)
    previous = role("get-role-holders")
    disabled = run("shell", "locksettings", "get-disabled")
    if disabled not in ("true", "false"):
        raise SystemExit("Expected a disposable emulator without credentials")
    def fixture(action):
        run("shell", f"am broadcast -a {action} -n '{PHONE}.test/fixture.TestLine$Incoming'")

    run("install", "-r", "-g", APK / "phone/debug/app-phone-debug.apk")
    run("install", "-r", "-t", APK / "androidTest/phone/debug/app-phone-debug-androidTest.apk")
    started = set()
    recovery_line = "5550104"

    def wait_for_notice():
        deadline = time.monotonic() + 12
        while time.monotonic() < deadline:
            if mobile_state() == "mCallState=1" and f"|{PHONE}|4601|" in run("shell", "cmd", "notification", "list"):
                return
            time.sleep(.25)
        raise SystemExit("No incoming notice after a cold start")

    try:
        run("shell", "wm", "dismiss-keyguard")
        role("add-role-holder", PHONE)
        if role("get-role-holders") != PHONE:
            raise SystemExit("Phone role unavailable")
        fixture("register")
        run("shell", "telecom", "set-phone-account-enabled", PHONE + ".test/fixture.TestLine", "fixture", "0")
        runner = ["shell", "am", "instrument", "-w", "-e", "modem", "yes", "-e", "firstLine", source,
                  "-e", "stress", "yes" if stress else "no", "-e", "class",
                  "com.example.scamcallmonitor.ModemTest", PHONE + ".test/androidx.test.runner.AndroidJUnitRunner"]
        with subprocess.Popen(adb + runner, stdout=subprocess.PIPE, text=True) as process:
            deadline = time.monotonic() + 120
            while process.poll() is None:
                if time.monotonic() > deadline:
                    process.terminate()
                    raise SystemExit("Modem exercise timed out")
                step = run("shell", f"run-as {PHONE} cat cache/modem-stage 2>/dev/null || true")
                if step in lines and step not in started:
                    started.add(step)
                    if step == "lock":
                        run("shell", "locksettings", "set-disabled", "false")
                        run("shell", "input", "keyevent", "KEYCODE_SLEEP")
                    elif step == "remote-end":
                        run("emu", "gsm", "cancel", lines["stress"])
                    elif lines[step] is None:
                        fixture("ring")
                    else:
                        run("emu", "gsm", "call", lines[step])
                time.sleep(.25)
            result = process.stdout.read()
            print(result)
            if "OK (1 test)" not in result or started != lines.keys():
                raise SystemExit("Phone integration test failed")
        if previous and previous != PHONE:
            run("shell", "input", "keyevent", "KEYCODE_WAKEUP")
            run("shell", "wm", "dismiss-keyguard")
            run("shell", "am", "kill", PHONE)
            # Wait for modem teardown and instrumentation removal before the cold call.
            time.sleep(3)
            if mobile_state() != "mCallState=0":
                raise SystemExit("Modem still busy after the decline")
            run("emu", "gsm", "call", recovery_line)
            wait_for_notice()
            role("add-role-holder", previous)
            if role("get-role-holders") != previous or mobile_state() != "mCallState=1":
                raise SystemExit("Role handoff interrupted the synthetic incoming call")
            print("Cold incoming notification and dialler replacement passed")
    finally:
        run("emu", "gsm", "cancel", recovery_line)
        for number in {lines[step] for step in started if lines[step]}:
            run("emu", "gsm", "cancel", number)
        run("shell", "input", "keyevent", "KEYCODE_WAKEUP")
        run("shell", "wm", "dismiss-keyguard")
        run("shell", "locksettings", "set-disabled", disabled)
        if previous:
            role("add-role-holder", previous)
        else:
            role("remove-role-holder", PHONE)
        if role("get-role-holders") != previous:
            raise SystemExit("Failed to restore the prior Phone role")
        fixture("remove")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("serial")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--fixture-first", action="store_true",
                      help="Use two test provider lines for the swap. Decline and role handoff still use GSM.")
    mode.add_argument("--stress", action="store_true",
                      help="Also exercise 20 rapid GSM hold/resume cycles, remote release and a replacement call.")
    args = parser.parse_args()
    main(args.serial, args.fixture_first, args.stress)
