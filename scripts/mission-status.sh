#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
WORKSPACE_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
cd "${WORKSPACE_ROOT}"

export PYTHONPATH="${WORKSPACE_ROOT}:${PYTHONPATH:-}"

python3 -m harness.cli --workspace "${WORKSPACE_ROOT}" status
