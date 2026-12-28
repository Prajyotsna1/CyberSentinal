#!/usr/bin/env bash
# Host-only. Physical checks and private signing are always separate commands.
set -euo pipefail
cd "$(dirname "$0")/.."
python3 -B scripts/test-build55-runner.py
./scripts/test-build54.sh
