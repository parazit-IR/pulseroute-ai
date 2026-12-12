"""Build and test suite validator for Java, Python, and TypeScript components."""
from __future__ import annotations

from pathlib import Path
from typing import Any, Dict

from harness.adapters.command_adapter import CommandAdapter


class BuildValidator:
    def __init__(self, workspace_root: Path) -> None:
        self.workspace_root = workspace_root
        self.cmd = CommandAdapter(workspace_root)

    def run_harness_tests(self) -> Dict[str, Any]:
        res = self.cmd.run(
            ["python3", "-m", "unittest", "discover", "-s", "harness/tests", "-v"]
        )
        return res.to_dict()

    def run_python_tests(self) -> Dict[str, Any]:
        venv_pytest = self.workspace_root / "ai-service" / ".venv" / "bin" / "pytest"
        cmd = [str(venv_pytest), "ai-service/tests", "-q"] if venv_pytest.exists() else ["python3", "-m", "pytest", "ai-service/tests", "-q"]
        return self.cmd.run(cmd, timeout_seconds=300).to_dict()

    def run_backend_tests(self) -> Dict[str, Any]:
        backend_dir = self.workspace_root / "backend"
        return self.cmd.run(["mvn", "-B", "test"], cwd=backend_dir, timeout_seconds=600).to_dict()

    def run_frontend_build(self) -> Dict[str, Any]:
        frontend_dir = self.workspace_root / "frontend"
        return self.cmd.run(["npm", "run", "build"], cwd=frontend_dir, timeout_seconds=300).to_dict()
