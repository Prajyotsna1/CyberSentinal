#!/bin/sh
# Timed Android UI exercise using only the bundled Lab recordings and an already imported Tiny pack.
set -eu
serial=${1:-emulator-5554}
case "$serial" in emulator-*) ;; *) echo 'Use a local emulator.' >&2; exit 2 ;; esac
package=com.example.scamcallmonitor.lab
test="$package.ExerciseFlowTest#l01_l02_l05_stepThroughCallsWithoutRealEffects"
output=$(adb -s "$serial" shell am instrument -w -e exerciseLabSpeech Tiny -e class "$test" \
    "$package.test/androidx.test.runner.AndroidJUnitRunner" | tr -d '\r')
if ! printf '%s\n' "$output" | grep -q '^OK (1 test)'; then
    printf '%s\n' "$output" >&2
    exit 1
fi
printf '%s\n' "$output" | awk -F, '
    /^DEMAND,1\.9\.5-dev-tiny,DANGER,[0-9]+$/ { demand=$0; d++; if ($4 > 5000) exit 1 }
    /^ADVICE,1\.9\.5-dev-tiny,NO_CLEAR_WARNING,[0-9]+$/ { advice=$0; a++; if ($4 > 5000) exit 1 }
    END {
        if (a != 1 || d != 1) exit 1
        print "fixture_id,pack_version,decision,tap_to_display_ms"
        print demand
        print advice
    }'
