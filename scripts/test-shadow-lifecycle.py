#!/usr/bin/env python3
"""Run extra L3 interruptions on a disposable, credential-free emulator."""
import re
import subprocess
import sys
import time

PACKAGE = "com.example.scamcallmonitor.pilot"


def main(serial):
    if not re.fullmatch("emulator-[0-9]+", serial):
        raise SystemExit("Expected a disposable emulator.")

    def adb(*args):
        return subprocess.check_output(["adb", "-s", serial, *args], text=True, timeout=30)

    if not adb("emu", "avd", "name").splitlines()[0].startswith("M48_") or \
            adb("shell", "getprop", "ro.hardware").strip() not in ("ranchu", "goldfish"):
        raise SystemExit("Use a disposable M48_ AVD with no lock credential.")

    for scenario in ("recreate", "screen", "death", "restart"):
        command = ["adb", "-s", serial, "shell", "am", "instrument", "-w",
                   "-e", "class", PACKAGE + ".shadow.ShadowLifecycleTest",
                   "-e", "shadowInterrupt", scenario, PACKAGE + ".test/androidx.test.runner.AndroidJUnitRunner"]
        with subprocess.Popen(command, text=True, stdout=subprocess.PIPE) as process:
            output = ""
            for line in process.stdout:
                output += line
                if scenario == "screen" and "Visible shadow countdown" in line:
                    try:
                        adb("shell", "input", "keyevent", "KEYCODE_SLEEP")
                        time.sleep(2)
                    finally:
                        adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
                        adb("shell", "wm", "dismiss-keyguard")
        if scenario == "death":
            success = "Visible shadow countdown" in output and re.search("Process (crashed|died)", output)
        else:
            success = "OK (1 test)" in output
        if not success:
            raise SystemExit(f"{scenario} failed\n{output}")
        print(f"{scenario} passed", flush=True)


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit("Supply one disposable emulator serial.")
    main(sys.argv[1])
