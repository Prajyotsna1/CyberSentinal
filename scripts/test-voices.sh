#!/bin/sh
# Run only on an isolated emulator with explicitly supplied public or synthetic fixtures.
set -eu
serial=${1:?Provide an emulator serial}
folder=${2:?Provide the prepared fixture and pack directory}
mode=${3:-voices}
case "$serial" in emulator-*) ;; *) exit 2 ;; esac
case "${4:-standard}" in
    standard) package=com.example.scamcallmonitor ;;
    lab) package=com.example.scamcallmonitor.lab ;;
    *) exit 2 ;;
esac
case "$mode" in
    voices) count=66 ;;
    prior) count=6 ;;
    public) count=40 ;;
    mixed) count=20 ;;
    *) exit 2 ;;
esac
device() { adb -s "$serial" "$@"; }
fixture=cache/voice-test
device shell run-as "$package" mkdir -p cache
device shell run-as "$package" mkdir "$fixture"
trap 'device shell run-as "$package" rm -r "$fixture"' EXIT

stage() {
    if [ -n "${2:-}" ]; then
        [ "$(shasum -a 256 "$folder/$1" | awk '{print $1}')" = "$2" ] || exit 1
    fi
    device shell -T "run-as $package sh -c 'cat > $fixture/$1'" < "$folder/$1"
}
stage ggml-tiny.bin be07e048e1e599ad46341c8d2a135645097a538221678b7acdd1b1919c6e1b21
if [ -e "$folder/indic_conformer_hi.onnx" ] || [ -e "$folder/indic_conformer_mr.onnx" ]; then
    stage indic_conformer_hi.onnx 915c71e04dd7e5378a4057fdebb252b3a587188e4e99db6d7ce0909ad5ad05fa
    stage indic_conformer_mr.onnx 1ea81e55c4b9b12624c9d02a5b9c1b6f7c871c78a55ff52d333f81cb5136eaf2
fi
if [ "$mode" = public ] || [ "$mode" = mixed ]; then
    langs='hi mr'
    if [ "$mode" = mixed ]; then langs=hi-Latn; fi
    for lang in $langs; do
        for num in $(seq 0 19); do
            id=$(printf '%s_%02d' "$lang" "$num")
            stage "$id.wav"
            stage "$id.txt"
        done
    done
    header=fixture_id,reference_characters,tiny_edits,indic_edits
    pattern='^(hi|mr|hi-Latn)_[0-9]{2},[0-9]+,[0-9]+,[0-9]+$'
else
    stage ggml-base.bin 60ed5bc3dd14eea856493d334349b405782ddcaf0028d4b5df4088345fba2efe
    for file in hi.wav mixed.wav advice.wav; do stage "$file"; done
    if [ "$mode" = voices ]; then
        for role in demand advice; do
            for voice in pratham rohan priyamvada; do
                stage "hi_${role}_$voice.wav"
                stage "mixed_${role}_$voice.wav"
            done
            for num in $(seq 0 8); do stage "mr_${role}_$num.wav"; done
        done
    fi
    header=fixture_id,configuration,decision,latency_ms
    pattern='^[a-z_0-9]+,(Tiny|Base)-indic,(DANGER|NO_CLEAR_WARNING|UNABLE|CAUTION),[0-9]+$'
fi
output=$(device shell am instrument -w -e voiceCheck "$mode" \
    -e class com.example.scamcallmonitor.media.VoiceEvaluationTest "$package.test/androidx.test.runner.AndroidJUnitRunner" | tr -d '\r')
if ! printf '%s\n' "$output" | grep -q '^OK (1 test)'; then
    printf '%s\n' "$output" >&2
    exit 1
fi
rows=$(printf '%s\n' "$output" | grep -E "$pattern")
[ "$(printf '%s\n' "$rows" | wc -l)" -eq "$count" ]
printf '%s\n%s\n' "$header" "$rows"
