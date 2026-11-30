#!/usr/bin/env bash
# CAP-40 repeatable demo reset (Unix / macOS / WSL).
#
# Wipes and recreates the PostgreSQL databases, then starts the application
# with the "demo" profile. Flyway migrates the schema and the deterministic
# demo fixture is seeded automatically on startup.
#
# Usage:
#   ./scripts/reset-demo.sh
#
# Press Ctrl+C to stop the server when the demonstration is finished.
set -euo pipefail

cd "$(dirname "$0")/.."

echo "==> Stopping and wiping the PostgreSQL container (if any)..."
docker compose down -v 2>/dev/null || true

echo "==> Starting PostgreSQL (creates 'ecommerce' and 'ecommerce_test')..."
docker compose up -d

echo "==> Migrating schema (Flyway) and seeding deterministic demo data..."
echo "    Press Ctrl+C to stop the server when the demo is finished."
./mvnw spring-boot:run -Dspring-boot.run.profiles=demo
