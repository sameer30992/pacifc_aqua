#!/usr/bin/env bash
# Production deploy gate: unit tests + ≥90% coverage must pass before build/up.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

echo "==> Pre-deploy: backend tests + 90% coverage"
bash "$ROOT/scripts/verify-backend.sh"

echo "==> Deploying production stack"
docker compose -f docker-compose.prod.yml -f docker-compose.prod.override.yml up -d --build

echo "==> Production deploy started"
