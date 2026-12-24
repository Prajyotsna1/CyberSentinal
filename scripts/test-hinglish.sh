#!/bin/sh
# Use a disposable emulator and public or synthetic fixtures only.
set -eu
serial=${1:?Provide an emulator serial}
folder=${2:?Provide the comparison directory from prepare-voice-evaluation.py}
mode=${3:-compare}
case "$serial" in emulator-*) ;; *) exit 2 ;; esac
pkg=com.example.scamcallmonitor
device() { adb -s "$serial" "$@"; }
fixture=cache/mixed-test
device shell run-as "$pkg" mkdir -p cache
device shell run-as "$pkg" mkdir "$fixture"
trap 'device shell run-as "$pkg" rm -r "$fixture"' EXIT
stage() {
    device shell -T "run-as $pkg sh -c 'cat > $fixture/$1'" < "$folder/$1"
}
case "$mode" in
    compare)
        for group in dev fresh regional; do
            last=19
            if [ "$group" = regional ]; then last=41; fi
            for n in $(seq 0 "$last"); do
                id=$(printf '%s_%02d' "$group" "$n")
                stage "$id.wav"
                stage "$id.txt"
            done
        done
        count=82
        header=fixture_id,reference_units,edits,english_terms,matched_terms,unreadable
        pattern='^(dev|fresh|regional)_[0-9]{2},[0-9]+,[0-9]+,[0-9]+,[0-9]+,[01]$'
        ;;
    technical|lekha)
        voices='0 1 2 3'
        count=12
        if [ "$mode" = lekha ]; then voices=3; count=3; fi
        for group in work request protect; do
            for n in $voices; do stage "${group}_$n.wav"; done
        done
        header=fixture_id,decision,matched_terms,reference_terms
        pattern='^(work|request|protect)_[0-3],(DANGER|CAUTION|NO_CLEAR_WARNING|UNABLE),[0-9]+,[0-9]+$'
        ;;
    *) exit 2 ;;
esac
result=$(device shell am instrument -w -e compareHinglish "$mode" \
    -e class com.example.scamcallmonitor.media.HinglishEvaluationTest \
    "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tr -d '\r')
if ! printf '%s\n' "$result" | grep -q '^OK (2 tests)'; then
    printf '%s\n' "$result" >&2
    exit 1
fi
rows=$(printf '%s\n' "$result" | grep -E "$pattern")
[ "$(printf '%s\n' "$rows" | wc -l)" -eq "$count" ]
printf '%s\n%s\n' "$header" "$rows"
