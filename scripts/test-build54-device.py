#!/usr/bin/env python3
"""Run the offline Build 56 suites on one dedicated USB phone or a named emulator.

Use full Standard, Connected and Lab suites or focused Guard and device Pilot
checks. No role, permission, network, lock or accessibility settings are
changed. Do not use a personal installation.
"""
import argparse
import hashlib
import json
import math
from pathlib import Path
import re
import runpy
import subprocess

ROOT = Path(__file__).resolve().parents[1]
BASE = "com.example.scamcallmonitor"
CHECKS = runpy.run_path(str(ROOT / "scripts/check-emulator-tests.py"))
PACKAGES = runpy.run_path(str(ROOT / "scripts/check-packages.py"))
MARKERS = (b"B54DraftCanary", b"b54privacy@invalid", b"private-canary-784301")
UPGRADE = BASE + ".Build54UpgradeTest"
SUFFIX = {"standard": "", "connected": ".connected", "lab": ".lab", "guard": ".guard",
          "pilot-device": ".pilot.device"}
FOCUSED = {
    "guard": ("GatewayDashboardTest", ("gatewayExplainsEveryLocalBlockerAtLargeFontScale",)),
    "pilot-device": ("PilotValidationTest", (
        "warningAtDoubleFontSizeOffersThreeIndependentActionsInEveryLanguage",
        "firstReadingIsProvisionalAndChangedNegationCannotWarn",
        "briefPauseBetweenClausesKeepsTheWholeUtterance",
        "playoutCanChangeRateOnlyBetweenCompleteOutputSamples",
        "fixtureCapturePreservesPcmAndWaitsForCompletionBeforeReplay",
    )),
}


def selection(track):
    if track not in FOCUSED:
        return [], CHECKS["suite"](track)
    # Never run an unfiltered phone or peer integration suite on hardware.
    names = {BASE + "." + name for name in ("Build54PrivacyTest", "PreviewPrivacyTest",
             "Build54UpgradeTest", "Build54AccessibilityTest", "CheckerAccessibilityTest")}
    common = CHECKS["suite"]("standard")
    expected = {case for case in common if case[0] in names}
    require({case[0] for case in expected} == names, "Missing focused suite")
    shared = (BASE + ".ShareIntakeTest", "p01_privateWindowsAndSavedStateExcludeDraftsAndIncomingShares")
    require(shared in common, "Missing shared draft privacy test")
    expected.add(shared)
    cls, methods = FOCUSED[track]
    expected.update((BASE + "." + cls, method) for method in methods)
    return ["-e", "class", ",".join(c + "#" + m for c, m in sorted(expected))], expected


def require(value, error):
    if not value:
        raise ValueError(error)


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def device_kind(emulator, qemu, hardware, product):
    virtual = qemu == "1" or hardware in ("ranchu", "goldfish") or "sdk_gphone" in product
    if emulator:
        require(re.fullmatch(r"emulator-\d+", emulator) and qemu == "1", "Expected a local emulator")
        return "emulator"
    require(not virtual and hardware and product and qemu in ("", "0"), "Expected a physical USB phone")
    return "physical"


def check_markers(data):
    for marker in MARKERS:
        require(marker not in data and marker.decode().encode("utf-16le") not in data,
                "A synthetic private value escaped the checker")


def run_result(raw, expected):
    # AndroidJUnitRunner may include the entire semantics tree on failure. Never persist it.
    try:
        return CHECKS["results"](raw, expected)
    except ValueError:
        failures = re.findall(r"\b(\w+Test\.kt:\d+)\)", raw)
        raise ValueError("Incomplete or failed Android suite. Test locations: " +
                         ", ".join(sorted(set(failures)))) from None


class Lab:
    def __init__(self, emulator):
        self.target = ["-s", emulator] if emulator else ["-d"]

    def adb(self, *args, binary=False, timeout=120):
        result = subprocess.run(["adb", *self.target, *args], timeout=timeout, capture_output=True)
        require(result.returncode == 0, f"adb {args[0]} failed on the selected device")
        return result.stdout if binary else result.stdout.decode(errors="replace").strip()

    def shell(self, *args):
        return self.adb("shell", *args)

    def preflight(self, emulator):
        def prop(name):
            return self.shell("getprop", name)
        kind = device_kind(emulator, prop("ro.kernel.qemu"), prop("ro.hardware"), prop("ro.product.name"))
        api = int(prop("ro.build.version.sdk"))
        require(api >= 31 and "arm64-v8a" in prop("ro.product.cpu.abilist").split(",") and
                prop("sys.boot_completed") == "1", "An Android 12+ arm64 device must be ready")
        ram = int(self.shell("head -1 /proc/meminfo").split()[1]) // 1024
        # Record the firmware family for the test matrix. Do not collect device or subscriber IDs.
        return dict(kind=kind, api=api, ram_mib=ram, manufacturer=prop("ro.product.manufacturer"),
            model=prop("ro.product.model"), firmware=prop("ro.build.version.incremental"),
            patch=prop("ro.build.version.security_patch"), airplane=self.shell(
            "settings get global airplane_mode_on") == "1", wifi=self.shell("settings get global wifi_on") == "1",
            font_scale=self.shell("settings get system font_scale"), languages=["en", "hi", "mr", "hi-Latn"])

    def installed(self, name):
        packages = self.shell("pm", "list", "packages", name).splitlines()
        if "package:" + name not in packages:
            return None
        path = self.shell("pm", "path", name).removeprefix("package:")
        require(re.fullmatch(r"/data/app/[A-Za-z0-9_.=~/-]+/base.apk", path), "Unexpected installation")
        return self.shell("sha256sum", path).split()[0]

    def install(self, apk, package, replace=False, testing=False):
        flags = (["-r"] if replace else []) + (["-t"] if testing else [])
        require("Success" in self.adb("install", *flags, apk), "Install failed")
        require(self.installed(package) == digest(apk), "Installed payload mismatch")

    def instrument(self, package, *args):
        return self.adb("shell", "am", "instrument", "-w", *args,
                        package + ".test/androidx.test.runner.AndroidJUnitRunner", timeout=1200)

    def upgrade(self, package, phase):
        data = self.instrument(package, "-r", "-e", "upgradePhase", phase, "-e", "class", UPGRADE)
        run_result(data, {case for case in CHECKS["suite"]("standard") if case[0] == UPGRADE})

    def cold_help(self, package, n):
        times = []
        for _ in range(n):
            result = self.shell("am", "start", "-W", "-S", "-n", package + "/" + BASE + ".MainActivity",
                                "-a", BASE + ".HELP_NOW")
            ms = re.search(r"^TotalTime: (\d+)$", result, re.M)
            require(ms and "Status: ok" in result and "LaunchState: COLD" in result, "Invalid cold start")
            times.append(int(ms[1]))
        return {"count": len(times), "p95_ms": sorted(times)[math.ceil(.95 * n) - 1], "max_ms": max(times)}

    def privacy(self, package):
        rows = self.shell("pm", "list", "packages", "-U", package).splitlines()
        uid, = [x.split("uid:")[1] for x in rows if x.startswith("package:" + package + " uid:")]
        require(uid.isdigit(), "Expected a package UID")
        log = self.adb("exec-out", "logcat", "-d", "--uid=" + uid, binary=True)
        require(b"TestRunner" in log, "Missing test log coverage")
        check_markers(log)
        # Limit the scan to this dedicated preview's private files. No filenames or bytes in the report.
        data = self.adb("shell", "-T", "run-as", package, "sh", "-c",
                        "'for d in files shared_prefs databases no_backup cache; do "
                        "if test -d $d; then find $d -type f -exec cat {} \\; || exit 1; fi; "
                        "done; echo SCAN54DONE'", binary=True)
        require(data.endswith(b"SCAN54DONE\n"), "Incomplete private storage scan")
        check_markers(data)
        return dict(markers=len(MARKERS), uid_log_matches=0, file_matches=0)

    def run(self, track, args):
        package = BASE + SUFFIX[track]
        pilot = track == "pilot-device"
        flavor = "pilot" if pilot else track
        folder = ROOT / "app/build" / ("deviceCalls" if pilot else "") / "outputs/apk"
        apk = folder / flavor / "debug" / f"app-{flavor}-debug.apk"
        tester = folder / "androidTest" / flavor / "debug" / f"app-{flavor}-debug-androidTest.apk"
        filters, expected = selection(track)
        PACKAGES["inspect"](apk, flavor, True, pilot)
        current = self.installed(package)
        test = self.installed(package + ".test")
        if args.fresh or args.upgrade_from:
            old = args.upgrade_from / f"CyberSentinel-55-{track}.apk" if args.upgrade_from else None
            require(test is None and (current is None or (old and current == digest(old))),
                    "Expected an empty test slot and either an empty app slot or the exact predecessor")
            if old:
                header = subprocess.check_output(["aapt", "dump", "badging", old], text=True).splitlines()[0]
                require(header.startswith(f"package: name='{package}' versionCode='55' "), "Wrong predecessor")
                def signer(file):
                    output = subprocess.check_output(["apksigner", "verify", "--print-certs", file], text=True)
                    return re.search(r"certificate SHA-256 digest: ([0-9a-f]{64})", output)[1]
                require(signer(old) == signer(apk), "Different signing identities")
            if current is None:
                self.install(old or apk, package)
            self.install(tester, package + ".test", testing=True)
            if old:
                self.upgrade(package, "before")
                self.install(apk, package, replace=True)
                self.upgrade(package, "after")
        else:
            require(current == digest(apk) and test == digest(tester), "Install the exact app and test APKs first")
        record = dict(package=package, suite="focused" if filters else "full",
                      apk_sha256=digest(apk), test_sha256=digest(tester),
                      upgraded_from=55 if args.upgrade_from else None)
        record["cold_help"] = self.cold_help(package, 10)
        print(track, "running offline tests", flush=True)
        raw = self.instrument(package, "-r", *filters)
        record["by_class"] = run_result(raw, expected)
        record["passed"] = sum(record["by_class"].values())
        record["privacy"] = self.privacy(package)
        require(self.installed(package) == record["apk_sha256"] and
                self.installed(package + ".test") == record["test_sha256"], "Payload changed during the run")
        return record


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("track", choices=SUFFIX)
    parser.add_argument("output", type=Path)
    target = parser.add_mutually_exclusive_group(required=True)
    target.add_argument("--usb", action="store_true", help="One authorized dedicated USB test phone")
    target.add_argument("--emulator", help="Serial for the disposable emulator")
    install = parser.add_mutually_exclusive_group()
    install.add_argument("--fresh", action="store_true", help="Install on an empty test device")
    install.add_argument("--upgrade-from", type=Path, help="Build 55 APK directory, empty device or matching preview installed")
    args = parser.parse_args()
    try:
        require(not args.output.exists(), "Use a new report path")
        device = Lab(args.emulator)
        record = device.preflight(args.emulator)
        record.update(device.run(args.track, args))
        record["scope"] = "Development instrumentation only. No manual or production approval."
        with args.output.open("x") as report:
            print(json.dumps(record, indent=2), file=report)
        print(record["kind"], args.track, record["passed"], "passed")
    except (OSError, ValueError, subprocess.SubprocessError) as error:
        parser.exit(1, f"Device verification stopped: {error}\n")


if __name__ == "__main__":
    main()
