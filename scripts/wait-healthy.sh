#!/usr/bin/env bash
set -euo pipefail

MAX_WAIT_SECONDS="${1:-120}"
ELAPSED=0

check_url() {
  local name="$1"
  local url="$2"
  if curl --noproxy '*' -fsS --max-time 3 "${url}" >/dev/null 2>&1; then
    return 0
  fi
  return 1
}

echo "[PulseRoute Health] Waiting up to ${MAX_WAIT_SECONDS}s for services to report healthy..."
while (( ELAPSED < MAX_WAIT_SECONDS )); do
  AI_OK=0
  BE_OK=0
  FE_OK=0
  check_url "ai-service" "http://127.0.0.1:${AI_SERVICE_PORT:-8000}/health" && AI_OK=1
  check_url "backend" "http://127.0.0.1:${BACKEND_PORT:-8080}/actuator/health" && BE_OK=1
  if check_url "frontend" "http://127.0.0.1:${FRONTEND_PORT:-3000}/" || check_url "frontend-dev" "http://127.0.0.1:5173/"; then
    FE_OK=1
  fi

  if (( AI_OK == 1 && BE_OK == 1 && FE_OK == 1 )); then
    echo "[PulseRoute Health] All core services are UP and healthy (${ELAPSED}s)."
    exit 0
  fi

  sleep 3
  ELAPSED=$(( ELAPSED + 3 ))
done

echo "[PulseRoute Health] ERROR: Timed out after ${MAX_WAIT_SECONDS}s (AI=${AI_OK}, Backend=${BE_OK}, Frontend=${FE_OK})." >&2
exit 1
