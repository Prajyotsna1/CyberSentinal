#!/bin/sh
# Run a synthetic device test using an explicitly supplied local model, never the user's installed pack.
set -eu
cd "$(dirname "$0")/.."
serial=${1:?Provide an emulator serial}
pack=${2:?Provide the path to eng.traineddata from tessdata_fast 4.1.0}
case "$serial" in emulator-*) ;; *) echo 'Expected an emulator serial' >&2; exit 2;; esac
case "${3:-standard}" in
    standard) package=com.example.scamcallmonitor ;;
    connected) package=com.example.scamcallmonitor.connected ;;
    lab) package=com.example.scamcallmonitor.lab ;;
    *) echo 'Use standard, connected or lab' >&2; exit 2 ;;
esac
digest=7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2
[ "$(shasum -a 256 "$pack" | awk '{print $1}')" = "$digest" ] || { echo 'Unexpected pack digest' >&2; exit 1; }
fixture=cache/fixture-eng.traineddata
adb -s "$serial" shell run-as "$package" mkdir -p cache
adb -s "$serial" shell run-as "$package" test ! -e "$fixture"
trap 'adb -s "$serial" shell run-as "$package" rm -f "$fixture"' EXIT
adb -s "$serial" shell -T "run-as $package sh -c 'cat > $fixture'" <"$pack"
output=$(adb -s "$serial" shell am instrument -w -e exerciseOcr true \
    -e class com.example.scamcallmonitor.media.OcrPackTest "$package.test/androidx.test.runner.AndroidJUnitRunner")
if ! printf '%s\n' "$output" | grep -q 'OK (1 test)'; then
    printf '%s\n' "$output" >&2
    exit 1
fi
row=$(printf '%s\n' "$output" | tr -d '\r' | grep -E '^otp_en_01,4\.1\.0,DANGER,[0-9]+$')
printf 'fixture_id,pack_version,decision,latency_ms\n%s\n' "$row"
