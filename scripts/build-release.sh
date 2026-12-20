#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
WORKSPACE_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
cd "${WORKSPACE_ROOT}"

VERSION="${1:-v1.0.1}"
ARCHIVE_NAME="pulseroute-ai-${VERSION}.zip"
CHECKSUM_NAME="${ARCHIVE_NAME}.sha256"

echo "[PulseRoute Release] Running pre-release security and state validation..."
python3 -m harness.cli security-scan
python3 -m harness.cli status

if [[ -f "${ARCHIVE_NAME}" ]]; then
  echo "[PulseRoute Release] Replacing existing ${ARCHIVE_NAME} only (other version archives remain untouched)..."
  rm -f "${ARCHIVE_NAME}" "${CHECKSUM_NAME}"
fi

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
  -x "./pulseroute-ai-*.zip" \
  -x "./pulseroute-ai-*.zip.sha256" \
  -x "*.gguf" \
  -x "*.safetensors"

sha256sum "${ARCHIVE_NAME}" > "${CHECKSUM_NAME}"
echo "[PulseRoute Release] Created ${ARCHIVE_NAME} ($(du -h "${ARCHIVE_NAME}" | cut -f1))"
cat "${CHECKSUM_NAME}"
