#!/usr/bin/env bash
# cleanup.sh — Stop Task Scheduler Day 03 services and prune unused Docker resources.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

CONTAINER_NAME="task-scheduler-day03"
JAR_PATTERN="task-scheduler-day03.*\.jar"

echo "==> Stopping Docker Compose services (if any)..."
if command -v docker >/dev/null 2>&1; then
  docker compose down --remove-orphans 2>/dev/null || true

  if docker ps -a --format '{{.Names}}' | grep -qx "$CONTAINER_NAME"; then
    echo "==> Stopping container: $CONTAINER_NAME"
    docker stop "$CONTAINER_NAME" >/dev/null 2>&1 || true
    docker rm "$CONTAINER_NAME" >/dev/null 2>&1 || true
  fi
else
  echo "    Docker not installed — skipping container cleanup."
fi

echo "==> Stopping local Java process (if running)..."
if pgrep -f "$JAR_PATTERN" >/dev/null 2>&1; then
  pkill -f "$JAR_PATTERN" || true
  echo "    Stopped Java process matching $JAR_PATTERN"
else
  echo "    No running Java process found."
fi

# Also free port 8080 if something is still bound
if command -v lsof >/dev/null 2>&1; then
  PIDS=$(lsof -ti :8080 2>/dev/null || true)
  if [[ -n "${PIDS}" ]]; then
    echo "==> Freeing port 8080 (PID(s): ${PIDS})"
    kill ${PIDS} 2>/dev/null || true
  fi
elif command -v fuser >/dev/null 2>&1; then
  fuser -k 8080/tcp 2>/dev/null || true
fi

echo "==> Removing Maven build output..."
rm -rf target/

if command -v docker >/dev/null 2>&1; then
  echo "==> Pruning unused Docker resources..."
  docker container prune -f
  docker image prune -f
  docker volume prune -f
  docker network prune -f
  echo "    Docker cleanup complete."
fi

echo "==> Done. Project is stopped and cleaned up."
