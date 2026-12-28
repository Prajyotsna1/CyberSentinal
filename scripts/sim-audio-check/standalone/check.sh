#!/bin/bash
# Offline only. Requires a clean, idle, disposable Android 16 emulator with the app installed.
set -euo pipefail
cd "$(dirname "$0")"
serial=${1:?Supply a disposable M50_ emulator serial}
[[ "$serial" =~ ^emulator-[0-9]+$ ]]
device() { "$ANDROID_HOME/platform-tools/adb" -s "$serial" "$@"; }
device shell getprop ro.boot.qemu.avd_name | grep -q '^M50_'
test "$(device shell getprop ro.kernel.qemu)" = 1
test "$(device shell getprop ro.build.version.sdk)" = 36
device shell dumpsys audio | grep '^- Actual mode = MODE_NORMAL'
device shell pm path dev.cybersentinel.transcript | grep '^package:'
if device shell pm path dev.cybersentinel.test | grep -q '^package:'; then
    echo 'Test package already installed, leaving it untouched.' >&2
    exit 1
fi
sdk="$ANDROID_HOME/platforms/android-36/android.jar"
tools="$ANDROID_HOME/build-tools/36.0.0"
work="$(mktemp -d)"
installed=false
cleanup() {
    if [ "$installed" = true ]; then device uninstall dev.cybersentinel.test; fi
    rm -rf "$work"
}
trap cleanup EXIT
javac --release 17 -classpath "$sdk" -d "$work" Verify.java
"$tools/d8" --min-api 31 --lib "$sdk" --output "$work" "$work/dev/cybersentinel/test/Verify.class"
"$tools/aapt2" link -I "$sdk" --manifest AndroidManifest.xml -o "$work/verify.apk"
(cd "$work" && zip -q verify.apk classes.dex)
"$tools/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android "$work/verify.apk"
device install -t --no-streaming --no-incremental "$work/verify.apk"
installed=true
result="$(device shell am instrument -w dev.cybersentinel.test/.Verify)"
printf '%s\n' "$result"
for test in model-and-consent-gate idle-refusal encrypted-roundtrip-and-delete encrypted-pages-and-upgrade duration-display remembered-pairing-roundtrip-and-delete; do
    grep -q "INSTRUMENTATION_RESULT: $test=true" <<<"$result"
done
version="$(device shell dumpsys package dev.cybersentinel.transcript | sed -n 's/.*versionCode=\([0-9]*\).*/\1/p' | head -n 1)"
if (( version >= 59 )); then
    grep -q "INSTRUMENTATION_RESULT: combined-components-and-pilot-screens=true" <<<"$result"
fi
