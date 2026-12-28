#!/usr/bin/env python3
"""Inspect offline builds, Guard and the isolated Phone and Pilot device APKs."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import xml.etree.ElementTree as ET
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "app/build/outputs"
APP = "com.example.scamcallmonitor"
SERVICE = APP + ".screening.IncomingScreeningService"
PHONE = APP + ".phone.PhoneService"
PILOT = APP + ".pilot.PeerService"
TELECOM = "androidx.core.telecom.internal.JetpackConnectionService"
ANDROID = "{http://schemas.android.com/apk/res/android}"
NATIVE = {"libandroidx.graphics.path.so", "libcs_media.so", "libjpeg.so", "libleptonica.so",
          "libonnxruntime.so", "libonnxruntime4j_jni.so", "libpngx.so", "libtesseract.so"}


def require(passed, message):
    if not passed:
        raise SystemExit(message)


def run(*args):
    return subprocess.check_output(args, cwd=ROOT, text=True)


def manifest(path, archive):
    with tempfile.TemporaryDirectory() as tmp:
        apk = path
        if path.suffix == ".aab":
            # Convert the actual bundle resources, independent of any intermediate manifest.
            require([n for n in archive.namelist() if n.endswith("/manifest/AndroidManifest.xml")]
                    == ["base/manifest/AndroidManifest.xml"], "Unexpected bundle module")
            proto = Path(tmp) / "resources.zip"
            with ZipFile(proto, "w") as data:
                for name in archive.namelist():
                    if name.startswith("base/res/") or name == "base/resources.pb":
                        data.writestr(name[5:], archive.read(name))
                data.writestr("AndroidManifest.xml", archive.read("base/manifest/AndroidManifest.xml"))
            apk = Path(tmp) / "resources.apk"
            run("aapt2", "convert", "--output-format", "binary", "-o", apk, proto)
        return ET.fromstring(run("apkanalyzer", "manifest", "print", apk))


def check_manifest(root, track, debug, device=False):
    package = APP if track == "standard" else APP + "." + track
    if device:
        package += ".device"
    require(root.get("package") == package, "Wrong application ID")
    if device:
        require(root.get(ANDROID+"versionCode") == ("56" if track == "pilot" else "47"), "Stale device test APK")
    elif track == "pilot":
        require(root.get(ANDROID+"versionCode") == "48", "Stale shadow preview APK")
    elif track in ("standard", "connected", "guard", "lab"):
        require(root.get(ANDROID+"versionCode") == "56", f"Stale {track} Build 56 APK")
    if track in ("standard", "connected", "lab", "guard") or (device and track == "pilot"):
        suffix = {"standard": "-dec-preview" if debug else "",
                  "connected": "-dec-preview-connected" if debug else "-connected",
                  "lab": "-dec-preview-lab", "guard": "-guard", "pilot": "-dec-device-pilot"}[track]
        require(root.get(ANDROID + "versionName") == "1.31.0" + suffix, "Wrong Build 56 version name")
    permissions = {p.get(ANDROID+"name") for p in root if p.tag.startswith("uses-permission")}
    allowed = {package + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"}
    if track == "guard":
        allowed.update("android.permission." + name for name in (
            "READ_PHONE_STATE", "CALL_PHONE", "USE_FULL_SCREEN_INTENT", "POST_NOTIFICATIONS", "INTERNET",
            "PACKAGE_USAGE_STATS"))
    if track == "lab":
        allowed.add("android.permission.READ_PHONE_STATE")
    if device:
        extras = {"READ_PHONE_STATE", "CALL_PHONE", "USE_FULL_SCREEN_INTENT"} if track == "phone" else {
            "INTERNET", "ACCESS_NETWORK_STATE", "RECORD_AUDIO", "FOREGROUND_SERVICE",
            "FOREGROUND_SERVICE_MICROPHONE", "FOREGROUND_SERVICE_PHONE_CALL", "BLUETOOTH_CONNECT",
            "MANAGE_OWN_CALLS", "MODIFY_AUDIO_SETTINGS", "CAMERA"}
        allowed.update("android.permission." + name for name in extras | {"POST_NOTIFICATIONS"})
    require(permissions == allowed, f"Unexpected permissions: {permissions ^ allowed}")
    app = root.find("application")
    require(app.get(ANDROID+"allowBackup") == "false" and app.get(ANDROID+"dataExtractionRules"),
            "Backup policy missing")
    reports = [p for p in app.findall("provider") if p.get(ANDROID+"name") == APP + ".media.ReportProvider"]
    require(len(reports) == 1 and reports[0].get(ANDROID+"authorities") == package + ".reports"
            and reports[0].get(ANDROID+"exported") == "false"
            and reports[0].get(ANDROID+"grantUriPermissions") == "true", "Unsafe report provider")
    require(app.get(ANDROID+"allowClearUserData", "true") == "true", "Local reset disabled")
    if not debug:
        for flag in ("debuggable", "testOnly"):
            require(app.get(ANDROID + flag, "false") == "false", f"Release has {flag} enabled")
    exports = {APP + ".MainActivity": None,
               "androidx.profileinstaller.ProfileInstallReceiver": "android.permission.DUMP"}
    if debug:
        exports.update({"androidx.activity.ComponentActivity": None,
                        "androidx.compose.ui.tooling.PreviewActivity": None})
    expected_services = {}
    if (device and track == "phone") or track == "guard":
        exports[APP + ".phone.DialActivity"] = None
        exports[PHONE] = "android.permission.BIND_INCALL_SERVICE"
        expected_services[PHONE] = ["android.telecom.InCallService"]
    elif device and track == "pilot":
        exports[TELECOM] = "android.permission.BIND_TELECOM_CONNECTION_SERVICE"
        exports["androidx.core.telecom.internal.MuteStateReceiver"] = None
        expected_services[TELECOM] = ["android.telecom.ConnectionService"]
        expected_services[PILOT] = []
        require(app.get(ANDROID + "usesCleartextTraffic") == "false", "Pilot permits cleartext")
    if track == "guard":
        require(app.get(ANDROID + "usesCleartextTraffic") == "false", "Guard permits cleartext")
    if track in ("connected", "guard"):
        exports[SERVICE] = "android.permission.BIND_SCREENING_SERVICE"
        expected_services[SERVICE] = ["android.telecom.CallScreeningService"]
    actual = {c.get(ANDROID+"name"): c.get(ANDROID+"permission") for c in app
              if c.get(ANDROID+"exported") == "true"}
    require(actual == exports, f"Unexpected exported components or bind permissions: {actual}")
    services = {s.get(ANDROID+"name"): [x.get(ANDROID+"name") for x in s.findall("intent-filter/action")]
                for s in app.findall("service")}
    require(services == expected_services, f"Unexpected services or actions: {services}")
    require(b"TelemetryInitializer" not in ET.tostring(root), "Unexpected telemetry")
    dial = [c.get(ANDROID+"name") for c in app for action in c.findall("intent-filter/action")
            if action.get(ANDROID+"name") == "android.intent.action.DIAL"]
    require(dial == ([APP + ".phone.DialActivity"] * 2 if (device and track == "phone") or track == "guard" else []),
            "Wrong dialler registration")


CLASSIFIER_SHA256 = "441634b2cc027e657af281282d21f294466e6e49fafd9cc514aca72f9848d830"


def check_classifier(raw):
    allowed = {"format", "trained_at", "labels", "benign_label", "analyzer", "ngram_min", "ngram_max",
               "lowercase", "sublinear_tf", "norm", "n_features", "n_train", "vocabulary", "idf",
               "weights", "intercept"}
    require(set(json.loads(raw)) == allowed, "Unexpected classifier fields or evaluation data")
    require(hashlib.sha256(raw).hexdigest() == CLASSIFIER_SHA256, "Unreviewed classifier digest")


def inspect(path, track, debug, device=False, pilot_lan=False):
    print("Checking", path.name, flush=True)
    with ZipFile(path) as archive:
        names = archive.namelist()
        require(len(names) == len(set(names)), "Duplicate archive entries")
        root = manifest(path, archive)
        check_manifest(root, track, debug, device)
        libs = {name for name in names if name.endswith(".so")}
        prefix = "base/" if path.suffix == ".aab" else ""
        check_classifier(archive.read(prefix + "assets/scam_model.json"))
        require(not any(name.endswith(("shipped_parity.json", "seed_parity.json", "scam_model_fixture.json",
                                       "misclassified.csv", "metrics.json", "confusion_matrix.png",
                                       "team_test_seed.csv", "parity_fixtures.json")) for name in names),
                "Test resource in application")
        for name, digest in {
            "indic-words.dat": "7b2e8deadb902270ba400881280b753180ccf00b9912bfbf68d2d7b536f4a711",
            "indic-words.txt": "25aab27b0fbf43e1a0acda18d1cc8e5b84b08f12953e00edd767095954f39fe4",
            "indic-check.dat": "359390d6a538cd9e4171a4759e6dd881251e35a1a07d28f2ddc9d327377ba0dc",
            "indic-check.txt": "c7d3edc680c6d56f3bbfb0e8bc8c7c72d679bae0290cd608bc2fbd6ca0eec467",
            "indic-words-8k.dat": "99b0d46e47de5def188cf36d82b61c8ea8efbb85aebeb0e72284db0040fe40af",
            "indic-check-8k.dat": "787d5c0b16caca956b1fd22779f51635cb8f28b48e8ba56a6433eec1360dcd3c",
        }.items():
            require(hashlib.sha256(archive.read(prefix + "assets/" + name)).hexdigest() == digest,
                    f"Unexpected acoustic model or vocabulary: {name}")
        for fixture in ("en.txt", "hi.txt", "mr.txt", "hinglish.txt", "corpus.json"):
            require(prefix + "assets/" + fixture not in names, "Test messages in application assets")
        voice = device and track == "pilot"
        native = NATIVE | ({"libjingle_peerconnection_so.so"} if voice else set())
        require(libs == {prefix + "lib/arm64-v8a/" + name for name in native},
                f"Unexpected native library set: {libs}")
        media = archive.read(prefix + "lib/arm64-v8a/libcs_media.so")
        require((b"PeerService_protectDiagnostics" in media) == voice, "Wrong Pilot diagnostic filter")
        host = ROOT / "out/pilot-link/public"
        for item in ("pilot-host.pem", "pilot-origin.txt"):
            asset = prefix + "assets/" + item
            require((asset in names) == (voice and not pilot_lan), "Wrong Pilot host assets")
            if voice and not pilot_lan:
                require(archive.read(asset) == (host / item).read_bytes(),
                        "Stale Pilot host configuration")
        for name in names:
            if name.startswith(prefix + "assets/"):
                with archive.open(name) as asset:
                    require(not name.endswith(".key") and b"PRIVATE KEY-----" not in asset.read(128),
                            "Unexpected key material")
        require(not any(re.search(r"shizuku|scrcpy|firebase|shellservice|\.jar$", n, re.I) for n in names),
                "Unexpected bridge, code or online asset")
        screening = False
        accounts = False
        device_classes = set()
        isolated = set()
        shadow = False
        policy = False
        live_end = False
        gateway = False
        for clip in ("near", "far", "advice", "demand"):
            require((prefix + f"assets/{clip}.wav" in names) == (track == "pilot"),
                    "Wrong pilot audio assets")
            require((prefix + f"assets/exercise/{clip}.wav" in names) == (track == "lab"),
                    "Wrong Lab audio assets")
        for name in names:
            if not name.endswith(".dex"):
                continue
            content = archive.read(name)
            if track == "guard":
                for marker in (b"Shizuku", b"/GuardIntegrationTest;", b"/LiveSpeechTest;", b"liveBenchmark", b"fixture.crt", b"guard-pin",
                               b"TWILIO_AUTH_TOKEN", b"api.twilio.com"):
                    require(marker not in content, f"Unexpected {marker} in Guard {name}")
            gateway |= b"Lcom/example/scamcallmonitor/gateway/RoutedCall;" in content
            live_end |= b"Lcom/example/scamcallmonitor/pilot/LiveEndPolicy;" in content
            shadow |= b"Lcom/example/scamcallmonitor/pilot/shadow/" in content
            policy |= b"Lcom/example/scamcallmonitor/pilot/shadow/ShadowPolicy;" in content
            for marker in (b"rikka/shizuku", b"scrcpy", b"/IShellService;", b"/ShellService;",
                           b"/LiveCallMonitorService;", b"/InCallDetectionService;", b"com/google/firebase/",
                           b"demo-cybersentinel", b"identitytoolkit.googleapis.com", b"/AccountEmulatorTest;",
                           b"/EmulatorAccount;", b"/AccountViewModel;", b"Use a test account",
                           b"Lfixture/TestLine;", b"/TestVoice;", b"/PeerDeviceTest;", b"/ModemTest;",
                           b"/ConfirmationRehearsal;", b"/ConfirmationRehearsalTest;", b"/ShadowPolicyTest;",
                           b"/ShadowFlowTest;", b"/ShadowLifecycleTest;", b"/Build54PrivacyTest;",
                           b"/Build54AccessibilityTest;", b"/Build54UpgradeTest;", b"B54DraftCanary", b"b54privacy@invalid"):
                require(marker not in content, f"Unexpected {marker} in {name}")
            screening |= SERVICE.replace(".", "/").encode() in content
            for marker in [PHONE, PILOT, "org.webrtc.PeerConnection"]:
                if ("L" + marker.replace(".", "/") + ";").encode() in content:
                    device_classes.add(marker)
            accounts |= b"com/example/scamcallmonitor/accounts/" in content
            for feature in ("phone", "pilot", "lab"):
                if f"Lcom/example/scamcallmonitor/{feature}/".encode() in content:
                    isolated.add(feature)
        require(screening == (track in ("connected", "guard")), "Wrong screening implementation")
        require(gateway == (track == "guard"), "Wrong voice gateway boundary")
        require(live_end == (voice or gateway), "Wrong live disconnection boundary")
        require(shadow == policy == (track == "pilot" and not device), "Wrong shadow policy boundary")
        expected_classes = {PILOT, "org.webrtc.PeerConnection"} if voice else ({PHONE} if device or gateway else set())
        require(device_classes == expected_classes, f"Wrong device code: {device_classes}")
        require(accounts == (track == "connected"), "Wrong account code boundary")
        expected = {track} if track in ("phone", "pilot", "lab") else set()
        if gateway:
            expected = {"phone", "pilot"}
        require(isolated == expected,
                f"Unexpected call features in {track}: {isolated}")
    if path.suffix == ".apk":
        run("zipalign", "-c", "-P", "16", "4", path)
        if debug:
            run("apksigner", "verify", path)
    return root


def audit(track, debug, device=False, extra_tasks=(), pilot_lan=False):
    """Build and inspect one variant. Release review also runs its matching JVM and lint tasks."""
    mode = "debug" if debug else "release"
    output = ROOT / "app/build/deviceCalls/outputs" if device else OUTPUT
    if pilot_lan:
        require(debug and device and track == "pilot", "LAN pairing requires the device Pilot")
        output = ROOT / "app/build/lanCalls/outputs"
    variant = track + mode.title()
    suffix = track.title() + mode.title()
    tasks = [":app:assemble" + suffix]
    if not debug:
        tasks.append(":app:bundle" + suffix)
    gradle = ["./gradlew", "--offline", "--max-workers=2"]
    if device:
        gradle.append("-PdeviceCalls=true")
    if pilot_lan:
        gradle.append("-PpilotLan=true")
    graph = run(*gradle, *tasks, "--dry-run")
    deps = run(*gradle, ":app:dependencies", "--configuration", variant + "RuntimeClasspath")
    require(not re.search(r"shizuku|scrcpy|firebase|FAILED", graph + deps, re.I),
            f"Forbidden or missing dependency in {variant}")
    subprocess.run(gradle + tasks + list(extra_tasks), cwd=ROOT, check=True)
    path = f"app-{track}-" + ("debug.apk" if debug else "release-unsigned.apk")
    apk = output / "apk" / track / mode / path
    root = inspect(apk, track, debug, device, pilot_lan)
    if device and not pilot_lan:
        # Gradle may clean a previous variant's outputs when the device flag changes.
        saved = ROOT / ("out/build56/device" if track == "pilot" else "out/m47/apks")
        saved.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(apk, saved / path)
    bundle = None
    if not debug:
        bundle = OUTPUT / "bundle" / variant / f"app-{track}-release.aab"
        bundled = inspect(bundle, track, debug)
        for attr in ("versionCode", "versionName"):
            require(root.get(ANDROID + attr) == bundled.get(ANDROID + attr), "APK and bundle versions differ")
    return apk, bundle, root, deps


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mode", choices=("debug", "release"))
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--device-calls", action="store_true")
    mode.add_argument("--pilot-lan", action="store_true")
    mode.add_argument("--guard", action="store_true")
    args = parser.parse_args()
    debug = args.mode == "debug"
    tracks = ["standard", "connected", "lab"]
    if args.guard:
        tracks = ["guard"]
    elif args.pilot_lan:
        tracks = ["pilot"]
    elif args.device_calls:
        require(debug, "Device calls are debug only")
        tracks = ["phone", "pilot"]
    elif debug:
        tracks.extend(["phone", "pilot"])
    for track in tracks:
        audit(track, debug, args.device_calls or args.pilot_lan, pilot_lan=args.pilot_lan)
    print("Package checks passed for", args.mode)


if __name__ == "__main__":
    main()
