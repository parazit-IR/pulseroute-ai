#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
WORKSPACE_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
cd "${WORKSPACE_ROOT}"

export PYTHONPATH="${WORKSPACE_ROOT}:${PYTHONPATH:-}"

CP_ID="${1:-CP-AUTO-$(date -u +%Y%m%d%H%M%S)}"
CP_PHASE="${2:-$(python3 -c 'import json; print(json.load(open(".mission/STATE.json"))["current_phase"])')}"
CP_SUMMARY="${3:-Verified incremental mission checkpoint}"
CP_TASK="${4:-}"

if [[ -n "${CP_TASK}" ]]; then
  python3 -m harness.cli --workspace "${WORKSPACE_ROOT}" checkpoint \
    --id "${CP_ID}" --phase "${CP_PHASE}" --summary "${CP_SUMMARY}" --task "${CP_TASK}"
else
  python3 -m harness.cli --workspace "${WORKSPACE_ROOT}" checkpoint \
    --id "${CP_ID}" --phase "${CP_PHASE}" --summary "${CP_SUMMARY}"
fi
