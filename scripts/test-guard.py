#!/usr/bin/env python3
"""Run synthetic GSM and loopback gateway tests on a disposable Android 16 M50_ AVD."""
import argparse
import hashlib
from pathlib import Path
import re
import subprocess
import sys
import time

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "out/guard"
APK = ROOT / "app/build/outputs/apk"
APP = "com.example.scamcallmonitor.guard"
TEST = "com.example.scamcallmonitor.GuardIntegrationTest"
RUNNER = APP + ".test/androidx.test.runner.AndroidJUnitRunner"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("serial")
    parser.add_argument("--tiny", type=Path, help="Run the English gateway test with this Tiny model")
    parser.add_argument("--skip-sim", action="store_true")
    scenario = parser.add_mutually_exclusive_group()
    scenario.add_argument("--warn", action="store_true", help="Check the default warning-only gateway route")
    scenario.add_argument("--withdraw", action="store_true", help="Simulate remote withdrawal during the countdown")
    scenario.add_argument("--continuous", action="store_true", help="Check a 20-second synthetic speech turn")
    scenario.add_argument("--keep", action="store_true", help="Cancel automatic hangup during the real countdown")
    args = parser.parse_args()
    if (args.warn or args.keep or args.continuous or args.withdraw) and not args.tiny:
        parser.error("Voice tests require --tiny")
    if not re.fullmatch("emulator-[0-9]+", args.serial):
        parser.error("Use a disposable emulator")
    mode = next((name for name in ("warn", "withdraw", "continuous", "keep") if getattr(args, name)), "end")
    adb = ["adb", "-s", args.serial]

    def run(*command):
        return subprocess.check_output(adb + list(command), text=True, timeout=80).strip()

    def write(filename, data):
        subprocess.run(adb + ["shell", "-T", f"run-as {APP} sh -c 'cat > {filename}'"],
                       check=True, timeout=45, input=data)

    def launch(method, option, value="yes"):
        return subprocess.Popen(adb + ["shell", "am", "instrument", "-w", "-e", option, value, "-e",
                                      "scenario", mode, "-e", "class", TEST + "#" + method, RUNNER], stdout=subprocess.PIPE, text=True)

    def check(proc):
        try:
            output, _ = proc.communicate(timeout=65)
        except subprocess.TimeoutExpired:
            proc.kill()
            raise
        print(output, flush=True)
        if proc.returncode != 0 or "OK (1 test)" not in output or TEST + ":." not in output:
            raise SystemExit("Guard instrumentation failed")

    def telecom_busy():
        # On the API 36 modem the console can list no calls after Android answers.
        return "[Call id=" in run("shell", "dumpsys telecom | sed -n '1,/mCallAudioManager:/p'")

    if (not run("emu", "avd", "name").startswith("M50_") or
            run("shell", "getprop ro.hardware") not in ("ranchu", "goldfish") or
            run("emu", "gsm", "list") != "OK" or telecom_busy()):
        parser.error("Requires an idle disposable M50_ emulator")
    OUT.mkdir(parents=True, exist_ok=True)
    run("install", "-r", "-g", APK / "guard/debug/app-guard-debug.apk")
    run("install", "-r", "-t", APK / "androidTest/guard/debug/app-guard-debug-androidTest.apk")
    run("shell", "wm dismiss-keyguard")
    def with_sim(method, number):
        # Telecom can retain the previous InCallService after the modem goes idle.
        # Starting a fresh instrumentation process during that binding kills the
        # previous owner and can route the next call to Android's fallback dialler.
        deadline = time.monotonic() + 12
        while True:
            state = run("shell", "dumpsys telecom | sed -n '/mInCallController:/,/CarModeTracker:/p'")
            if ("ServiceConnections" in state and APP not in state and "InCallServiceImpl" not in state
                    and not telecom_busy() and run("emu", "gsm", "list") == "OK"):
                break
            if time.monotonic() >= deadline:
                raise SystemExit("Previous Telecom binding is still active")
            time.sleep(.25)
        run("shell", "run-as", APP, "rm", "-f", "cache/sim-ready")
        started = False
        proc = launch(method, "voice" if method == "loopbackVoice" else "sim",
                      "sim" if method == "loopbackVoice" else "yes")
        try:
            deadline = time.monotonic() + 15
            while time.monotonic() < deadline and proc.poll() is None:
                if run("shell", f"run-as {APP} test -f cache/sim-ready && echo ready || true") == "ready":
                    started = run("emu", "gsm", "call", number) == "OK"
                    break
                time.sleep(.2)
            check(proc)
        finally:
            if number in run("emu", "gsm", "list"):
                run("emu", "gsm", "cancel", number)
            if started and telecom_busy():
                run("shell", "input keyevent KEYCODE_ENDCALL")
                run("shell", "wm dismiss-keyguard")

    def voice():
        if not args.tiny:
            return
        model = args.tiny.read_bytes()
        if hashlib.sha256(model).hexdigest() != "be07e048e1e599ad46341c8d2a135645097a538221678b7acdd1b1919c6e1b21":
            parser.error("Unexpected Tiny model")
        run("shell", "run-as", APP, "mkdir", "-p", "no_backup/speech")
        write("no_backup/speech/model", model)
        key, cert, pin = (OUT / name for name in ("fixture.key", "fixture.crt", "test.pin"))
        pin.unlink(missing_ok=True)
        subprocess.run(["openssl", "req", "-newkey", "rsa:2048", "-nodes", "-x509", "-days", "1", "-subj",
                        "/CN=localhost", "-addext", "subjectAltName=DNS:localhost", "-keyout", key, "-out", cert],
                       check=True, stderr=subprocess.DEVNULL)
        write("cache/guard-crt", cert.read_bytes())
        run("reverse", "--no-rebind", "tcp:18443", "tcp:18443")
        host = subprocess.Popen(["node", "gateway/test/phone.mjs", mode], cwd=ROOT)
        try:
            deadline = time.monotonic() + 10
            while not pin.exists() and time.monotonic() < deadline and host.poll() is None:
                time.sleep(.05)
            write("cache/guard-pin", pin.read_bytes())
            if args.skip_sim:
                check(launch("loopbackVoice", "voice"))
            else:
                with_sim("loopbackVoice", "+12025550111")
            if host.wait(timeout=12) != 0:
                raise SystemExit("Unexpected simulated provider outcome")
        finally:
            host.terminate()
            host.wait(timeout=5)
            run("reverse", "--remove", "tcp:18443")
            run("shell", "run-as", APP, "rm", "-f", "cache/guard-crt", "cache/guard-pin")
            for tmp in (key, cert, pin):
                tmp.unlink(missing_ok=True)

    if args.skip_sim:
        return voice()
    old = {"DIALER": run("shell", "telecom get-default-dialer"),
           "CALL_SCREENING": run("shell", "cmd role get-role-holders android.app.role.CALL_SCREENING")}
    try:
        for role in old:
            run("shell", "cmd", "role", "add-role-holder", "android.app.role." + role, APP)
        check(launch("configureDisposableScreening", "sim"))
        subprocess.run([sys.executable, "-B", ROOT / "scripts/test-screening.py", args.serial, "--guard"], check=True)
        with_sim("answerAndDisconnectEmulatedSim", "+16505550124")
        with_sim("blockedMatchWithoutRejectionWarnsWhileRinging", "+16505550123")
        previous_access = run("shell", "cmd", "appops", "get", APP, "GET_USAGE_STATS")
        match = re.search(r"GET_USAGE_STATS: (allow|ignore|deny|default|foreground)", previous_access)
        try:
            run("shell", "cmd", "appops", "set", APP, "GET_USAGE_STATS", "allow")
            with_sim("automaticAppWarningOnEmulatedSim", "+16505550125")
        finally:
            run("shell", "cmd", "appops", "set", APP, "GET_USAGE_STATS", match[1] if match else "default")
        voice()
    finally:
        for role, previous in old.items():
            if previous and previous != "null":
                run("shell", "cmd", "role", "add-role-holder", "android.app.role." + role, previous)
            else:
                run("shell", "cmd", "role", "remove-role-holder", "android.app.role." + role, APP)


if __name__ == "__main__":
    main()
