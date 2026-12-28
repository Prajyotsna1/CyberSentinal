#!/usr/bin/env bash
# Host tests only. Phone and emulator runs are explicit and have separate reports.
set -euo pipefail
cd "$(dirname "$0")/.."
python3 -B scripts/test-build54-runner.py
./scripts/test-build53.sh
