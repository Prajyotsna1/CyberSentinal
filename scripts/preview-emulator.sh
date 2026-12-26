#!/bin/sh
# Reinstall on one local AVD without uninstalling or clearing app data.
set -eu
cd "$(dirname "$0")/.."
serial=${1:-emulator-5554}
case "$serial" in
  emulator-[0-9]*) ;;
  *) echo "Expected a local emulator serial from adb devices." >&2; exit 2 ;;
esac
if [ "$(adb -s "$serial" get-state)" != device ]; then
  echo "Start $serial before previewing the app." >&2
  exit 1
fi
track=${2:-standard}
case "$track" in
  standard) variant=StandardDebug; package=com.example.scamcallmonitor ;;
  connected) variant=ConnectedDebug; package=com.example.scamcallmonitor.connected ;;
  lab) variant=LabDebug; package=com.example.scamcallmonitor.lab ;;
  phone) variant=PhoneDebug; package=com.example.scamcallmonitor.phone ;;
  pilot) variant=PilotDebug; package=com.example.scamcallmonitor.pilot ;;
  *) echo "Choose standard, connected, lab, phone or pilot." >&2; exit 2 ;;
esac
if [ "$#" -gt 3 ] || { [ "$#" -eq 3 ] && [ "$3" != --test ]; }; then
  echo "Usage: $0 emulator-5554 [standard|connected|lab|phone|pilot] [--test]" >&2
  exit 2
fi
test_mode=${3:-}
if [ "$test_mode" = --test ]; then
  ./gradlew --offline ":app:assemble$variant" ":app:test${variant}UnitTest" ":app:assemble${variant}AndroidTest"
else
  ./gradlew ":app:assemble$variant"
fi
adb -s "$serial" install -r "app/build/outputs/apk/$track/debug/app-$track-debug.apk"
if [ "$test_mode" = --test ]; then
  adb -s "$serial" install -r -t "app/build/outputs/apk/androidTest/$track/debug/app-$track-debug-androidTest.apk"
  ./scripts/wait-emulator-ui.sh "$serial"
  # am instrument can return success even when a test fails or a process dies.
  result=$(mktemp)
  trap 'rm -f "$result"' EXIT
  adb -s "$serial" shell am instrument -w "$package.test/androidx.test.runner.AndroidJUnitRunner" | tee "$result"
  if ! grep -Eq '^OK \([1-9][0-9]* tests?\)' "$result"; then
    echo "Missing successful Android test result for $track." >&2
    exit 1
  fi
fi
adb -s "$serial" shell am start -W -n "$package/com.example.scamcallmonitor.MainActivity"
