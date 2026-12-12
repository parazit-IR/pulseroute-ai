"""Git inspection and safe incremental checkpoint commit adapter."""
from __future__ import annotations

from pathlib import Path
from typing import Any, Dict, Optional

from harness.adapters.command_adapter import CommandAdapter


class GitAdapter:
    def __init__(self, workspace_root: Path) -> None:
        self.workspace_root = workspace_root
        self.cmd = CommandAdapter(workspace_root)

    def inspect_state(self) -> Dict[str, Any]:
        branch_res = self.cmd.run(["git", "rev-parse", "--abbrev-ref", "HEAD"])
        branch = branch_res.stdout.strip() if branch_res.returncode == 0 else "main"

        commit_res = self.cmd.run(["git", "rev-parse", "HEAD"])
        commit = commit_res.stdout.strip() if commit_res.returncode == 0 else "UNCOMMITTED"

        status_res = self.cmd.run(["git", "status", "--porcelain"])
        lines = [ln for ln in status_res.stdout.splitlines() if ln.strip()]
        untracked = sum(1 for ln in lines if ln.startswith("??"))
        modified = len(lines) - untracked

        return {
            "branch": branch or "main",
            "commit": commit if len(commit) >= 7 else "UNCOMMITTED",
            "working_tree_clean": len(lines) == 0,
            "untracked_count": untracked,
            "modified_count": modified,
        }

    def checkpoint_commit(self, message: str) -> Optional[str]:
        """Stage tracked and safe workspace files (respecting .gitignore) and create a commit."""
        add_res = self.cmd.run(["git", "add", "-A"])
        if add_res.returncode != 0:
            raise RuntimeError(f"git add failed: {add_res.stderr}")

        status = self.inspect_state()
        if status["working_tree_clean"] and status["commit"] != "UNCOMMITTED":
            return status["commit"]

        commit_res = self.cmd.run(["git", "commit", "-m", message])
        if commit_res.returncode != 0 and "nothing to commit" not in (
            commit_res.stdout + commit_res.stderr
        ):
            raise RuntimeError(f"git commit failed: {commit_res.stderr or commit_res.stdout}")

        return self.inspect_state()["commit"]
