# CAP-40 repeatable demo reset (Windows PowerShell).
#
# Wipes and recreates the PostgreSQL databases, then starts the application
# with the "demo" profile. Flyway migrates the schema and the deterministic
# demo fixture is seeded automatically on startup.
#
# Usage:
#   .\scripts\reset-demo.ps1
#
# Press Ctrl+C to stop the server when the demonstration is finished.

$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")

Write-Host "==> Stopping and wiping the PostgreSQL container (if any)..."
docker compose down -v 2>$null

Write-Host "==> Starting PostgreSQL (creates 'ecommerce' and 'ecommerce_test')..."
docker compose up -d

Write-Host "==> Migrating schema (Flyway) and seeding deterministic demo data..."
Write-Host "    Press Ctrl+C to stop the server when the demo is finished."
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=demo"
