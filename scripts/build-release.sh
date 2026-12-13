#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
WORKSPACE_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
cd "${WORKSPACE_ROOT}"

ARCHIVE_NAME="pulseroute-ai-v1.0.0.zip"
CHECKSUM_NAME="${ARCHIVE_NAME}.sha256"

echo "[PulseRoute Release] Running pre-release security and state validation..."
python3 -m harness.cli security-scan
python3 -m harness.cli status

rm -f "${ARCHIVE_NAME}" "${CHECKSUM_NAME}"

echo "[PulseRoute Release] Packaging clean release archive ${ARCHIVE_NAME}..."
zip -r -q "${ARCHIVE_NAME}" . \
  -x "./.git/*" \
  -x "*/node_modules/*" \
  -x "*/.venv/*" \
  -x "*/venv/*" \
  -x "./backend/target/*" \
  -x "./frontend/dist/*" \
  -x "*/__pycache__/*" \
  -x "*/.pytest_cache/*" \
  -x "./tests/e2e/test-results/*" \
  -x "./tests/e2e/playwright-report/*" \
  -x "./.env" \
  -x "./${ARCHIVE_NAME}" \
  -x "./${CHECKSUM_NAME}" \
  -x "*.gguf" \
  -x "*.safetensors"

sha256sum "${ARCHIVE_NAME}" > "${CHECKSUM_NAME}"
echo "[PulseRoute Release] Created ${ARCHIVE_NAME} ($(du -h "${ARCHIVE_NAME}" | cut -f1))"
cat "${CHECKSUM_NAME}"
