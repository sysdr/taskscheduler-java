#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

echo "==> Stopping Docker Compose services (if running)..."
docker compose down --remove-orphans 2>/dev/null || true

echo "==> Stopping project container (if running)..."
docker stop task-scheduler-day02 2>/dev/null || true
docker rm task-scheduler-day02 2>/dev/null || true

echo "==> Stopping local Java process on port 8080 (if any)..."
if command -v lsof >/dev/null 2>&1; then
  PIDS=$(lsof -ti :8080 2>/dev/null || true)
  if [[ -n "${PIDS}" ]]; then
    echo "    Killing PID(s): ${PIDS}"
    kill ${PIDS} 2>/dev/null || true
  fi
elif command -v fuser >/dev/null 2>&1; then
  fuser -k 8080/tcp 2>/dev/null || true
fi

echo "==> Removing Maven build output..."
rm -rf target/

echo "==> Pruning unused Docker resources..."
docker container prune -f
docker image prune -f
docker network prune -f
docker volume prune -f

echo "==> Cleanup complete."
