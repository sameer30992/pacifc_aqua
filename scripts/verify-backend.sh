#!/usr/bin/env bash
# Run backend unit tests and enforce ≥90% JaCoCo line coverage.
# Exit non-zero if tests fail or coverage is below the gate (blocks prod deploy).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT/server"

echo "==> Backend unit tests + coverage (≥90%)"
mvn -B verify

REPORT="$ROOT/server/target/site/jacoco/index.html"
if [[ -f "$REPORT" ]]; then
  echo "==> Coverage report: $REPORT"
fi

echo "==> Backend verify OK"
