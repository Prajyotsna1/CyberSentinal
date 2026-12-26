#!/bin/sh
# Use the test package's synthetic fixtures and an isolated copy of the pinned pack.
set -eu
cd "$(dirname "$0")/.."
serial=${1:?Provide an emulator serial}
pack=${2:?Provide the path to ggml-tiny.bin or ggml-base.bin}
case "$serial" in emulator-*) ;; *) exit 2 ;; esac
case "${3:-standard}" in
    standard) package=com.example.scamcallmonitor ;;
    connected) package=com.example.scamcallmonitor.connected ;;
    lab) package=com.example.scamcallmonitor.lab ;;
    *) exit 2 ;;
esac
case "$(shasum -a 256 "$pack" | awk '{print $1}')" in
    be07e048e1e599ad46341c8d2a135645097a538221678b7acdd1b1919c6e1b21) model=Tiny ;;
    60ed5bc3dd14eea856493d334349b405782ddcaf0028d4b5df4088345fba2efe) model=Base ;;
    *) echo 'Unexpected speech digest' >&2; exit 1 ;;
esac
fixture=cache/fixture-speech
adb -s "$serial" shell run-as "$package" mkdir -p cache
adb -s "$serial" shell run-as "$package" test ! -e "$fixture"
trap 'adb -s "$serial" shell run-as "$package" rm -f "$fixture"' EXIT
adb -s "$serial" shell -T "run-as $package sh -c 'cat > $fixture'" < "$pack"
output=$(adb -s "$serial" shell am instrument -w -e exerciseSpeech "$model" \
    -e class com.example.scamcallmonitor.media.AudioFileTest "$package.test/androidx.test.runner.AndroidJUnitRunner")
if ! printf '%s\n' "$output" | tr -d '\r' | grep -qx 'OK (3 tests)'; then
    printf '%s\n' "$output" >&2
    exit 1
fi
rows=$(printf '%s\n' "$output" | tr -d '\r' | grep -E '^(en|control|hi|mr|hinglish|hi_advice|mr_advice|mixed_advice|mr_demand|mixed_demand)_(wav|m4a),1\.9\.5-dev-(tiny|base),(UNABLE|NO_CLEAR_WARNING|CAUTION|DANGER),[0-9]+$')
[ "$(printf '%s\n' "$rows" | wc -l)" -eq 11 ]
printf 'fixture_id,pack_version,decision,latency_ms\n%s\n' "$rows"
