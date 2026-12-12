#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
WORKSPACE_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
cd "${WORKSPACE_ROOT}"

export PYTHONPATH="${WORKSPACE_ROOT}:${PYTHONPATH:-}"

echo "[PulseRoute Supervisor] Starting autonomous mission runner in ${WORKSPACE_ROOT}..."
python3 -m harness.tools.mission_supervisor --workspace "${WORKSPACE_ROOT}" "$@"
