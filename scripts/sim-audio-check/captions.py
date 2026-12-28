"""Inspect caption capabilities on one Android phone without placing a call or installing anything."""

import argparse
from pathlib import Path
import subprocess
import tempfile
import xml.etree.ElementTree as ET


ANDROID = "{http://schemas.android.com/apk/res/android}"


def inspect_package(adb, package, flags=(), components=()):
    paths = subprocess.run([*adb, "shell", "pm", "path", package], text=True,
                           capture_output=True, timeout=20)
    if paths.returncode == 1 and not paths.stdout and not paths.stderr:
        print(f"{package} unavailable")
        return
    paths.check_returncode()
    # Only examine the installed base APK. Never read app storage or query providers.
    base = paths.stdout.splitlines()[0].removeprefix("package:")
    if not base.startswith("/") or not base.endswith(".apk"):
        raise ValueError(f"Unexpected package path for {package}")
    with tempfile.TemporaryDirectory() as directory:
        apk = str(Path(directory) / "base.apk")
        subprocess.run([*adb, "pull", base, apk], check=True, capture_output=True, timeout=90)
        root = ET.fromstring(subprocess.check_output(
            ["apkanalyzer", "manifest", "print", apk], timeout=45))
    if root.get("package") != package:
        raise ValueError(f"Unexpected manifest for {package}")
    print(package, root.get(ANDROID + "versionName", "unknown version"))
    metadata = {m.get(ANDROID + "name"): m.get(ANDROID + "value", "resource")
                for m in root.findall("application/meta-data")}
    for key in flags:
        print(f"  {key} = {metadata.get(key, 'undeclared')}")
    protections = {p.get(ANDROID + "name"): p.get(ANDROID + "protectionLevel")
                   for p in root.findall("permission")}
    for name in components:
        node = next((n for n in root.findall("application/*")
                     if n.get(ANDROID + "name", "").endswith("." + name)), None)
        if node is None:
            print(f"  {name} absent from base manifest")
            continue
        permission = node.get(ANDROID + "permission")
        protection = protections.get(permission)
        if protection == "0x12":
            protection = "signature|privileged"
        details = f"exported={node.get(ANDROID + 'exported', 'unspecified')}"
        if permission:
            details += f" permission={permission} ({protection or 'see permission owner'})"
        print(f"  {name} {details}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("serial", help="Device from adb devices")
    adb = ["adb", "-s", parser.parse_args().serial]

    def shell(*args):
        return subprocess.check_output([*adb, "shell", *args], text=True, timeout=20).strip()

    print(shell("getprop", "ro.product.model"), "Android", shell("getprop", "ro.build.version.release"),
          shell("getprop", "ro.build.version.incremental"))
    print("Dialler", shell("cmd", "role", "get-role-holders", "android.app.role.DIALER"))
    for action in ("com.android.settings.action.live_caption", "android.settings.CAPTIONING_SETTINGS"):
        target = shell("cmd", "package", "resolve-activity", "--brief", "-a", action)
        print(action, target.splitlines()[-1] if target else "unknown")
    service = shell("cmd", "overlay", "lookup", "android",
                    "android:string/config_defaultSystemCaptionsManagerService")
    print("Default system captions service", service or "(empty)")
    inspect_package(adb, "com.xiaomi.aiasst.vision",
                    flags=("isSupportAiSubtitles", "isSupportOfflineAiSubtitles", "isSupportVoiceTrans"))
    inspect_package(adb, "com.miui.accessibility",
                    components=("TransparentService", "TranslateStateProvider"))
    inspect_package(adb, "com.google.android.dialer", components=("SodaAudioFileDescriptorProvider",))
    print("Settings and manifest checks only. No live transcript or scam detection tested.")


if __name__ == "__main__":
    main()
