#!/usr/bin/env bash
# Development fixtures are independent of the optional, external qualification run.
set -euo pipefail
cd "$(dirname "$0")/.."
python3 -B scripts/check-core-corpus.py
./scripts/test-build52.sh
