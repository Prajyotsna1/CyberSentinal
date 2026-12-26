#!/usr/bin/env python3
"""Exercise a temporary test-signed M7 Hold preview on an empty, offline M7_ API 36 AVD."""
import argparse
import csv
from datetime import date
import io
import json
from pathlib import Path
import re
import runpy
import subprocess
import sys
import time
from xml.etree import ElementTree as ET

SCRIPTS = Path(__file__).resolve().parent
APK = runpy.run_path(str(SCRIPTS / "test-release-apk.py"))
APP = APK["POLICY"]["APP"]
ROLE = "android.app.role.CALL_SCREENING"
PICKER = "com.android.permissioncontroller"
HELP = {
    "हिंदी": "पैसे गए या खाते से कटे",
    "मराठी": "पैसे गेले किंवा खात्यातून वजा झाले",
    "Hinglish": "Mere paise gaye ya account se kate",
    "English": "I lost money or saw a debit",
}


def require(condition, message):
    if not condition:
        raise ValueError(message)


def validate_calls(data, count, rejection_off):
    rows = list(csv.DictReader(io.StringIO(data)))
    require(len(rows) == count, "Missing screening callbacks")
    delays = []
    for n, row in enumerate(rows):
        case = ("blocked", "allowed", "unlisted")[n % 3]
        expected = "Reject" if case == "blocked" and not rejection_off else "Allow"
        ms = int(row["bound_to_decision_ms"])
        require(row["trial"] == str(n + 1) and row["fixture"] == case
                and row["expected"] == row["actual"] == expected and 0 <= ms < 2000,
                "Unexpected Telecom result")
        delays.append(ms)
    p95 = sorted(delays)[(95 * count + 99) // 100 - 1]
    require(p95 < 500, "Emulator screening p95 exceeded the budget")
    return {"callbacks": count, "reject": sum(r["actual"] == "Reject" for r in rows),
            "allow": sum(r["actual"] == "Allow" for r in rows), "p95_ms": p95, "max_ms": max(delays)}


def control(tree, package, label, attr="text", last=False):
    # Compose exposes the switch label on a child. Only the checkable node owns its state.
    def matches(node):
        if attr == "switch":
            return node.get("checkable") == "true" and any(
                child.get("content-desc") == label for child in node.iter("node"))
        return node.get(attr) == label

    nodes = [n for n in tree.iter("node") if n.get("package") == package and matches(n)]
    if nodes:
        return nodes[-1 if last else 0]


class Guest:
    def __init__(self, serial, package):
        require(re.fullmatch(r"emulator-[0-9]+", serial), "Use a local emulator serial")
        self.serial = serial
        self.package = package

    def adb(self, *args, timeout=20):
        return subprocess.check_output(["adb", "-s", self.serial, *args], text=True, timeout=timeout).strip()

    def shell(self, *args):
        return self.adb("shell", *args)

    def holder(self):
        return self.shell("cmd", "role", "get-role-holders", ROLE)

    def preflight(self):
        require(self.shell("getprop", "ro.kernel.qemu") == "1"
                and self.shell("getprop", "ro.build.version.sdk") == "36"
                and self.shell("getprop", "sys.boot_completed") == "1"
                and re.fullmatch(r"M7_[A-Za-z0-9_]+\s+OK", self.adb("emu", "avd", "name")),
                "Use a disposable, fully booted M7_ API 36 emulator")
        require(not self.shell("pm", "list", "packages", APP) and not self.holder()
                and self.adb("emu", "gsm", "list") == "OK", "Use an empty AVD with no screening role or calls")
        require(self.shell("settings", "get", "global", "airplane_mode_on") == "1"
                and self.shell("settings", "get", "global", "wifi_on") == "0",
                "Start in airplane mode with Wi-Fi off")

    def see(self, label, *, package=None, attr="text", last=False):
        # Only match nodes in the expected app. Never save UI dumps or Telecom logs.
        for _ in range(4):
            dump = self.adb("exec-out", "uiautomator", "dump", "/dev/tty")
            xml, end, _ = dump.partition("</hierarchy>")
            if end:
                node = control(ET.fromstring(xml + end), package or self.package, label, attr, last)
                if node is not None:
                    return node
            time.sleep(.3)
        raise ValueError(f"Missing control: {label}")

    def tap(self, label, **options):
        node = self.see(label, **options)
        require(node.get("enabled") == "true", f"Disabled control: {label}")
        x, y, right, bottom = map(int, re.findall(r"\d+", node.attrib["bounds"]))
        require(x < right and y < bottom, "Control is outside the screen")
        self.shell("input", "tap", str((x + right) // 2), str((y + bottom) // 2))
        time.sleep(.4)

    def launch(self, help_now=False):
        action = APP + ".HELP_NOW" if help_now else "android.intent.action.MAIN"
        result = self.shell("am", "start", "-W", "-S", "-n", self.package + "/" + APP + ".MainActivity",
                            "-a", action)
        require("Status: ok" in result, "Cold start failed")

    def verify_installed(self, digest):
        path = self.shell("pm", "path", self.package).removeprefix("package:")
        require(re.fullmatch(r"/data/app/[A-Za-z0-9_.=~/-]+/base.apk", path)
                and self.shell("sha256sum", path).split()[0] == digest, "Installed APK mismatch")

    def replace(self, signed, digest):
        self.launch()
        self.tap("मराठी", attr="content-desc")
        self.launch(help_now=True)
        self.see(HELP["मराठी"])
        require("Success" in self.adb("install", "-r", signed, timeout=120), "Replacement failed")
        self.verify_installed(digest)
        self.launch(help_now=True)
        self.see(HELP["मराठी"])
        print("Marathi Help survived in-place replacement", flush=True)

    def manual_help(self):
        self.launch()
        for language, recovery in HELP.items():
            self.tap(language, attr="content-desc")
            self.launch(help_now=True)
            self.see(recovery)
            self.shell("input", "keyevent", "BACK")
            time.sleep(.5)
            print("Offline Help passed in", language, flush=True)

    def calls(self, output, count, off):
        args = [sys.executable, SCRIPTS / "test-screening.py", self.serial, "--calls", str(count)]
        if off:
            args.append("--rejection-off")
        with output.open("x") as log:
            subprocess.run(args, stdout=log, check=True, timeout=15 * count + 30)
        return validate_calls(output.read_text(), count, off)

    def screening(self, output):
        self.tap("System")
        self.see("Incoming screening · Off")
        self.tap("Choose screening app")
        self.tap("CyberSentinel Connected", package=PICKER)
        self.tap("SET AS DEFAULT", package=PICKER)
        self.see("Enable screening")
        require(self.holder() == self.package, "Role selection failed")
        self.tap("Number rules (0)")
        for number, rule in (("+16505550123", "Block"), ("+16505550124", "Allow")):
            self.tap("Add number")
            if rule == "Block":
                self.tap(rule)
            self.tap("android.widget.EditText", attr="class")
            self.shell("input", "text", number)
            self.see(number + " · " + rule)
            self.tap("Save")
        self.tap("Close")
        self.tap("Enable screening")
        self.see("Turn off screening")
        self.tap("Reject blocked numbers", attr="switch")
        self.tap("Reject blocked numbers", last=True)
        require(self.see("Reject blocked numbers", attr="switch").get("checked") == "true",
                "Rejection is not armed")
        self.shell("input", "keyevent", "HOME")
        self.shell("cmd", "connectivity", "airplane-mode", "disable")
        self.shell("svc", "wifi", "disable")
        for _ in range(30):
            if self.shell("getprop", "gsm.operator.numeric"):
                break
            time.sleep(1)
        print("Running 50 synthetic incoming calls", flush=True)
        active = self.calls(output / "screening.csv", 50, False)

        # Observe loss on resume, then re-grant. Stored rules must survive but stay disarmed.
        self.shell("cmd", "role", "remove-role-holder", ROLE, self.package)
        require(not self.holder(), "Could not withdraw screening role")
        self.launch()
        self.tap("System")
        self.see("Choose screening app")
        self.see("Number rules (2)")
        self.shell("cmd", "role", "add-role-holder", ROLE, self.package)
        self.launch()
        self.tap("System")
        self.see("Enable screening")
        self.see("Number rules (2)")
        require(self.see("Reject blocked numbers", attr="switch").get("checked") == "false",
                "Rejection unexpectedly re-armed")
        self.shell("input", "keyevent", "HOME")
        disarmed = self.calls(output / "disarmed.csv", 3, True)
        # Rehearse the local rollback control with the screening role still held.
        self.launch()
        self.tap("System")
        self.tap("Enable screening")
        self.tap("Reject blocked numbers", attr="switch")
        self.tap("Reject blocked numbers", last=True)
        require(self.see("Reject blocked numbers", attr="switch").get("checked") == "true",
                "Could not prepare screening rollback")
        self.tap("Turn off screening")
        self.see("Enable screening")
        self.launch()
        self.tap("System")
        self.see("Number rules (2)")
        self.see("Enable screening")
        require(self.see("Reject blocked numbers", attr="switch").get("checked") == "false",
                "Rejection remained armed after local rollback")
        self.shell("input", "keyevent", "HOME")
        disabled = self.calls(output / "disabled.csv", 3, True)
        self.shell("cmd", "connectivity", "airplane-mode", "enable")
        self.launch(help_now=True)
        self.see(HELP["English"])
        return {"active": active, "after_role_regrant": disarmed, "after_user_disable": disabled,
                "offline_help_after_disable": True}


def run(serial, folder, output, previous=None):
    with APK["signed_previews"](folder, previous) as previews:
        signed, facts = previews[-1]
        initial, old = previews[0]
        guest = Guest(serial, facts["package"])
        guest.preflight()
        output.mkdir(mode=0o700, parents=True, exist_ok=False)
        dialer = guest.shell("cmd", "role", "get-role-holders", "android.app.role.DIALER")
        signed_hash = APK["POLICY"]["digest"](signed)
        report = {"date": date.today().isoformat(), "kind": "emulator", "signing": "disposable",
                  "api": 36, "image": guest.shell("getprop", "ro.build.id"),
                  "revision": facts["revision"], "package": guest.package,
                  "unsigned_sha256": facts["sha256"]["unsigned.apk"], "installed_sha256": signed_hash}
        require("Success" in guest.adb("install", initial, timeout=120), "Preview installation failed")
        try:
            initial_hash = APK["POLICY"]["digest"](initial)
            guest.verify_installed(initial_hash)
            if previous is not None:
                guest.replace(signed, signed_hash)
                report["replacement"] = {"previous_unsigned_sha256": old["sha256"]["unsigned.apk"],
                                         "previous_installed_sha256": initial_hash,
                                         "previous_code": old["version_code"], "new_code": facts["version_code"],
                                         "preserved_help_language": "mr"}
            guest.manual_help()
            report["offline_help"] = ["hi", "mr", "hi-Latn", "en"]
            if facts["track"] == "connected":
                report["screening"] = guest.screening(output)
            require(guest.shell("cmd", "role", "get-role-holders", "android.app.role.DIALER") == dialer,
                    "Default phone app changed")
        finally:
            if guest.holder() == guest.package:
                guest.shell("cmd", "role", "remove-role-holder", ROLE, guest.package)
            guest.shell("cmd", "connectivity", "airplane-mode", "enable")
            guest.shell("svc", "wifi", "disable")
            require("Success" in guest.adb("uninstall", guest.package), "Could not remove disposable preview")
        (output / "emulator.json").write_text(json.dumps(report, indent=2) + "\n")
        print(f"{facts['track']} emulator checks passed. Production remains on Hold.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("serial")
    parser.add_argument("folder", type=Path, help="full private unsigned review")
    parser.add_argument("output", type=Path, help="new directory for development results")
    parser.add_argument("--previous", type=Path, help="first install this earlier unsigned Hold preview")
    args = parser.parse_args()
    try:
        run(args.serial, args.folder, args.output, args.previous)
    except (ValueError, OSError, KeyError, ET.ParseError, subprocess.SubprocessError) as error:
        parser.exit(1, f"Emulator check failed: {error}\n")
