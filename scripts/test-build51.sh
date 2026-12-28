#!/usr/bin/env bash
# Run the local Build 51 checks without touching a device or a provider.
set -euo pipefail
cd "$(dirname "$0")/.."
python="${ML_PYTHON:-python3}"
python3 -B scripts/release-source.py
python3 -B scripts/test-release.py
python3 -B scripts/test-evaluation.py
python3 -B scripts/test-emulator-checks.py
node --check scripts/account-deletion/delete.mjs
node --test backend/test/contract.test.js gateway/test/*.test.mjs scripts/pilot-pair.test.mjs
"$python" -B ml/test_model_export.py

tasks=()
for track in Standard Connected Guard Lab Phone Pilot; do
    tasks+=(":app:test${track}DebugUnitTest")
    case "$track" in
        Standard|Connected|Guard)
            tasks+=(":app:test${track}ReleaseUnitTest" ":app:lint${track}Release") ;;
    esac
    case "$track" in
        Standard|Connected|Guard|Lab)
            tasks+=(":app:assemble${track}DebugAndroidTest") ;;
    esac
done
./gradlew --offline --max-workers=2 --continue "${tasks[@]}"
for mode in release debug; do
    python3 -B scripts/check-packages.py "$mode"
    python3 -B scripts/check-packages.py "$mode" --guard
    ./scripts/check-standard.sh "$mode"
done
"$python" -B ml/test_model_export.py --packages \
    app/build/outputs/apk/{standard,connected,lab,guard}/{debug,release}/*.apk \
    app/build/outputs/bundle/{standard,connected,lab,guard}Release/*.aab
