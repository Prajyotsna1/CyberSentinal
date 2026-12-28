#!/usr/bin/env bash
# Run the current app matrix and the extra Build 52 speech checks without a device.
set -euo pipefail
cd "$(dirname "$0")/.."
python3 -B scripts/test-pilot-readiness.py
python3 -B scripts/test-live-benchmark.py
./scripts/test-build51.sh
if [[ -f out/pilot-link/public/pilot-host.pem ]]; then
    ./gradlew --offline --max-workers=2 -PdeviceCalls=true :app:assemblePilotDebug \
        :app:assemblePilotDebugAndroidTest :app:testPilotDebugUnitTest
    python3 -B -c 'import runpy; runpy.run_path("scripts/check-packages.py")["audit"]("pilot", True, True)'
else
    echo 'Private Pilot requires an initialized lab host. Shared speech tests ran in Guard.' >&2
fi
