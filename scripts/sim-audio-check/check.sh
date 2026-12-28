#!/bin/bash
# Test-only input check. The default idle mode never starts a recorder. No audio samples are read.
set -euo pipefail
mode=${2:-idle}
serial=${1:?Specify the adb serial of an idle Android 12+ test phone}
sdk=${ANDROID_HOME:?Set ANDROID_HOME}
tools="$sdk/build-tools/36.0.0"
android="$sdk/platforms/android-36/android.jar"
if [ ! -f "$android" ]; then android="$sdk/platforms/android-37.0/android.jar"; fi
dir="$(cd "$(dirname "$0")" && pwd)"
work="$(mktemp -d)"
package=dev.cybersentinel.audiocheck
installed=false
manual=${3:-}
remote=/sdcard/Download/CyberSentinel-Mic-Check.apk
staged=false
device() { "$sdk/platform-tools/adb" -s "$serial" "$@"; }
cleanup() {
    if [ "$installed" = true ]; then device uninstall "$package" || echo "Remove $package on the test phone."; fi
    if [ "$staged" = true ]; then device shell rm -f "$remote" || echo "Remove $remote on the test phone."; fi
    rm -rf "$work"
}
trap cleanup EXIT
device get-state | grep -qx device
if device shell pm path "$package" | grep -q '^package:'; then
    echo "Input check already installed. Leaving it untouched." >&2
    exit 1
fi
case "$mode" in
    idle) ;;
    phone-speaker)
        [[ "$serial" != emulator-* ]]
        test "$(device shell getprop ro.kernel.qemu)" != 1
        test "$(device shell 'dumpsys telecom | sed -n "1,/mCallAudioManager:/p" | grep -c "\[Call id="')" = 0 ;;
    emulator-baseline|emulator-speaker)
        [[ "$serial" == emulator-* ]]
        device emu avd name | grep -q '^M50_'
        test "$(device shell getprop ro.kernel.qemu)" = 1 ;;
    *) exit 2 ;;
esac
manifest="$dir/AndroidManifest.xml"
if [ "$manual" = "--manual-install" ]; then
    test "$mode" = phone-speaker
    # Android's on-phone installer requires a standard APK. Keep the same app ID and permission.
    sed 's/ android:testOnly="true"//' "$manifest" > "$work/AndroidManifest.xml"
    manifest="$work/AndroidManifest.xml"
fi
mkdir "$work/classes"
javac --release 17 -classpath "$android" -d "$work/classes" "$dir/"*.java
"$tools/d8" --min-api 31 --lib "$android" --output "$work" "$work/classes/dev/cybersentinel/audiocheck/"*.class
"$tools/aapt2" link -I "$android" --manifest "$manifest" -o "$work/check.apk"
(cd "$work" && zip -q check.apk classes.dex)
"$tools/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android "$work/check.apk"
if [ "$manual" = "--manual-install" ]; then
    device shell test ! -e "$remote"
    device push "$work/check.apk" "$remote"
    staged=true
    echo "Install CyberSentinel-Mic-Check.apk from Downloads."
    deadline=$((SECONDS+300))
    while ! device shell pm path "$package" | grep -q '^package:'; do
        if [ "$SECONDS" -ge "$deadline" ]; then echo "Installation timed out"; exit 1; fi
        sleep 2
    done
    # Verify the installed APK matches this build before running or removing it.
    path="$(device shell pm path "$package" | sed -n '1s/^package://p')"
    test "$(device shell sha256sum "$path" | cut -d' ' -f1)" = "$(shasum -a 256 "$work/check.apk" | cut -d' ' -f1)"
else
    device install --no-incremental -t "$work/check.apk"
fi
installed=true
if [ "$mode" != phone-speaker ]; then
    device shell pm grant "$package" android.permission.RECORD_AUDIO || echo "Use the Android permission dialog."
fi
run_check() { device shell am instrument -w -e mode "$1" "$package/.InputCheck"; }
if [ "$mode" = phone-speaker ]; then
    # Filter on the handset. No phone numbers or other call details cross USB.
    state() {
        local states
        states="$(device shell 'dumpsys telecom | sed -n "1,/mCallAudioManager:/p" | grep -F "[Call id=" | grep -ioE "state=[A-Z_]+|emergency|voip=true" || true')" || return 1
        case "$states" in
            '') echo idle ;;
            state=ACTIVE) echo active ;;
            state=DIALING|state=CONNECTING|state=SELECT_PHONE_ACCOUNT) echo pending ;;
            *) echo stop ;;
        esac
    }
    preflight="$(run_check idle)"
    printf '%s\n' "$preflight"
    grep -q 'MIC=initialized' <<< "$preflight"
    test "$(state)" = idle
    echo "Ready for one outgoing test call. Waiting up to 4 minutes."
    until_time=$((SECONDS+240))
    started=false
    result=""
    while [ "$SECONDS" -lt "$until_time" ]; do
        case "$(state)" in
            active)
                started=true
                result="$(run_check phone-speaker)"
                if ! grep -q 'route=not-ready' <<< "$result"; then break; fi ;;
            pending) started=true ;;
            idle) if [ "$started" = true ]; then echo "Call ended"; exit 1; fi ;;
            *) echo "Ineligible call or connection lost"; exit 1 ;;
        esac
        sleep 1
    done
else
    result="$(run_check "$mode")"
fi
printf '%s\n' "$result"
grep -q '^INSTRUMENTATION_CODE: -1' <<< "$result"
if [ "$mode" = idle ]; then
    grep -q 'MIC=initialized' <<< "$result"
else
    for source in MIC VOICE_RECOGNITION VOICE_COMMUNICATION; do
        grep -Eq " $source=(not-)?silenced$" <<< "$result"
    done
fi
