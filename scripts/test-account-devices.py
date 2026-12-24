#!/usr/bin/env python3
"""Run only against two disposable AVDs and the local Firebase demo emulators."""

import argparse
from pathlib import Path
import re
import subprocess
import uuid

ROOT = Path(__file__).resolve().parents[1]
APK = ROOT / 'app/build/accountSandbox/outputs/apk'
PACKAGE = "com.example.scamcallmonitor.connected.sandbox"
TEST = "com.example.scamcallmonitor.accounts.AccountSandboxTest"


def adb(device, *args, data=None):
    return subprocess.run(["adb", "-s", device, *args], input=data, check=True,
                          stdout=subprocess.PIPE, timeout=180).stdout.decode(errors="replace")


def phase(device, step):
    ui_tests = {"language": "#localizedOfflineChoice", "UI": "#explicitAccountAndReviewedSummary",
                "open-review": "#remoteDeletionInvalidatesTheOpenPreviewAndQueue"}
    args = [] if step in ui_tests else ["-e", "phase", step]
    test = ui_tests.get(step, "#twoDevices")
    result = adb(device, "shell", "am", "instrument", "-w", *args, "-e", "class", TEST + test,
                 PACKAGE + ".test/androidx.test.runner.AndroidJUnitRunner")
    if "OK (1 test)" not in result.splitlines():
        # Never echo a potentially sensitive Compose semantics dump.
        lines = re.findall(r"AccountSandboxTest.kt:[0-9]+", result)
        raise RuntimeError(f"Failed {step} on {device} at {lines}")
    print(device, step, "passed", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("first")
    parser.add_argument("second")
    pair = parser.parse_args()
    devices = [pair.first, pair.second]
    if len(set(devices)) != 2 or not all(re.fullmatch(r"emulator-[0-9]+", d) for d in devices):
        parser.error("Provide two distinct local AVD serials")
    subprocess.run(["./gradlew", "--offline", "--max-workers=2", "-PaccountSandbox=true",
                    ":app:assembleConnectedDebug", ":app:assembleConnectedDebugAndroidTest"],
                   cwd=ROOT, check=True)
    fixture = f"{uuid.uuid4()}@example.invalid\n{uuid.uuid4()}\n{uuid.uuid4()}\n".encode()
    mappings = []
    staged = []
    try:
        for device in devices:
            for port in ("tcp:9099", "tcp:5001"):
                if port in adb(device, "reverse", "--list").split():
                    raise RuntimeError(f"Already forwarded on {device}: {port}")
                adb(device, "reverse", "--no-rebind", port, port)
                mappings.append((device, port))
            adb(device, "install", "-r", str(APK / "connected/debug/app-connected-debug.apk"))
            adb(device, "install", "-r", "-t",
                str(APK / "androidTest/connected/debug/app-connected-debug-androidTest.apk"))
            staged.append(device)
            adb(device, "shell", "-T", "run-as", PACKAGE, "sh", "-c",
                "'mkdir -p cache && cat > cache/account-pair'", data=fixture)
        phase(pair.second, "language")
        phase(pair.second, "UI")
        phase(pair.second, "open-review")
        for step, device in zip(["create", "import", "delete", "revoked"], devices * 2):
            phase(device, step)
    finally:
        for device in staged:
            adb(device, "shell", "run-as", PACKAGE, "rm", "-f", "cache/account-pair")
        for device, port in mappings:
            adb(device, "reverse", "--remove", port)


if __name__ == "__main__":
    main()
