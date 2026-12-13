#!/usr/bin/env bash
set -euo pipefail

BACKEND_URL="${BACKEND_URL:-http://127.0.0.1:8080}"
SEED="${SIMULATION_SEED:-42}"

echo "[PulseRoute Seed] Authenticating as admin against ${BACKEND_URL}..."
TOKEN=$(curl --noproxy '*' -fsS -X POST "${BACKEND_URL}/api/v1/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"Admin@1234"}' | python3 -c "import sys,json; print(json.load(sys.stdin)['token'])")

echo "[PulseRoute Seed] Resetting and seeding synthetic FMCG network with seed=${SEED}..."
curl --noproxy '*' -fsS -X POST "${BACKEND_URL}/api/v1/simulation/control" \
  -H "Authorization: Bearer ${TOKEN}" \
  -H "Content-Type: application/json" \
  -d "{\"action\":\"RESEED\",\"seed\":${SEED}}" | python3 -m json.tool

echo "[PulseRoute Seed] Re-indexing synthetic bilingual organizational SOP knowledge base..."
curl --noproxy '*' -fsS -X POST "${BACKEND_URL}/api/v1/knowledge/reindex" \
  -H "Authorization: Bearer ${TOKEN}" \
  -H "Content-Type: application/json" | python3 -m json.tool

echo "[PulseRoute Seed] Seed completed."
