#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
WORKSPACE_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
cd "${WORKSPACE_ROOT}"

NO_PROXY=localhost,127.0.0.1,::1 ai-service/.venv/bin/python tests/integration/run_mashhad_crisis_demo.py
