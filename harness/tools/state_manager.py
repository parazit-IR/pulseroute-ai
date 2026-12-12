"""Atomic, schema-validated persistent mission state manager and startup reconciler."""
from __future__ import annotations

import json
import os
import tempfile
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Callable, Dict, List, Optional

from harness.adapters.git_adapter import GitAdapter
from harness.validators.state_validator import StateValidator


def utc_now_iso() -> str:
    return datetime.now(timezone.utc).isoformat()


def atomic_write_json(
    target_path: Path,
    payload: Dict[str, Any],
    validator_fn: Optional[Callable[[Dict[str, Any]], None]] = None,
) -> None:
    """Validate payload against schema and atomically replace target JSON file."""
    if validator_fn is not None:
        validator_fn(payload)

    target_path.parent.mkdir(parents=True, exist_ok=True)
    serialized = json.dumps(payload, indent=2, ensure_ascii=False) + "\n"

    fd, tmp_name = tempfile.mkstemp(
        prefix=f".{target_path.name}.",
        suffix=".tmp",
        dir=str(target_path.parent),
    )
    tmp_path = Path(tmp_name)
    try:
        with os.fdopen(fd, "w", encoding="utf-8") as fh:
            fh.write(serialized)
            fh.flush()
            os.fsync(fh.fileno())
        os.replace(str(tmp_path), str(target_path))
    except Exception:
        if tmp_path.exists():
            tmp_path.unlink(missing_ok=True)
        raise


class MissionStateManager:
    def __init__(self, workspace_root: Path) -> None:
        self.workspace_root = workspace_root.resolve()
        self.mission_dir = self.workspace_root / ".mission"
        self.state_path = self.mission_dir / "STATE.json"
        self.backlog_path = self.mission_dir / "BACKLOG.json"
        self.checkpoint_path = self.mission_dir / "CHECKPOINT.json"
        self.mission_md_path = self.mission_dir / "MISSION.md"
        self.exec_log_path = self.mission_dir / "EXECUTION_LOG.md"
        self.handoff_path = self.mission_dir / "HANDOFF.md"
        self.validator = StateValidator(self.workspace_root)
        self.git = GitAdapter(self.workspace_root)

    def read_state(self) -> Dict[str, Any]:
        data = json.loads(self.state_path.read_text(encoding="utf-8"))
        self.validator.validate_state(data)
        return data

    def write_state(self, state: Dict[str, Any]) -> Dict[str, Any]:
        state["git"] = self.git.inspect_state()
        state["updated_at"] = utc_now_iso()
        atomic_write_json(self.state_path, state, self.validator.validate_state)
        return state

    def read_backlog(self) -> Dict[str, Any]:
        data = json.loads(self.backlog_path.read_text(encoding="utf-8"))
        self.validator.validate_backlog(data)
        return data

    def write_backlog(self, backlog: Dict[str, Any]) -> Dict[str, Any]:
        backlog["updated_at"] = utc_now_iso()
        atomic_write_json(self.backlog_path, backlog, self.validator.validate_backlog)
        return backlog

    def read_checkpoint(self) -> Dict[str, Any]:
        data = json.loads(self.checkpoint_path.read_text(encoding="utf-8"))
        self.validator.validate_checkpoint(data)
        return data

    def write_checkpoint(self, checkpoint: Dict[str, Any]) -> Dict[str, Any]:
        atomic_write_json(self.checkpoint_path, checkpoint, self.validator.validate_checkpoint)
        return checkpoint

    def append_log(self, event: str, detail: str, role: str = "Mission Orchestrator") -> None:
        self.exec_log_path.parent.mkdir(parents=True, exist_ok=True)
        entry = f"- **[{utc_now_iso()}]** (`{role}`) **{event}**: {detail}\n"
        with self.exec_log_path.open("a", encoding="utf-8") as fh:
            fh.write(entry)

    def reconcile_startup(self) -> Dict[str, Any]:
        """Execute the mandatory 7-step startup reconciliation sequence."""
        # 1. Read MISSION.md
        if not self.mission_md_path.exists():
            raise FileNotFoundError(f"Missing {self.mission_md_path}")
        mission_charter = self.mission_md_path.read_text(encoding="utf-8")

        # 2. Read STATE.json and CHECKPOINT.json
        state = self.read_state()
        checkpoint = self.read_checkpoint()

        # 3. Inspect actual Git state
        git_state = self.git.inspect_state()

        # 4. Reconcile mission state with actual repository state
        backlog = self.read_backlog()
        done_ids = [t["id"] for t in backlog["tasks"] if t["status"] == "DONE"]
        pending_ids = [t["id"] for t in backlog["tasks"] if t["status"] != "DONE"]

        state["completed_tasks"] = done_ids
        state["pending_tasks"] = pending_ids
        state["git"] = git_state

        # 5 & 6. Check active tasks and pending tests; determine next unfinished task
        next_task: Optional[Dict[str, Any]] = None
        done_set = set(done_ids)
        for task in backlog["tasks"]:
            if task["status"] in ("IMPLEMENTATION", "CODE_REVIEW", "UNIT_TESTS", "INTEGRATION_TESTS", "QA_REVIEW"):
                next_task = task
                break
        if next_task is None:
            for task in backlog["tasks"]:
                if task["status"] != "DONE" and all(dep in done_set for dep in task["dependencies"]):
                    next_task = task
                    break

        if next_task is not None:
            state["active_task"] = next_task["id"]
            state["active_task_dependencies"] = next_task["dependencies"]
            state["assigned_agent"] = next_task["role"]
            state["current_phase"] = next_task["phase"]
            state["next_executable_action"] = (
                next_task.get("verification_command")
                or f"Execute task {next_task['id']}: {next_task['title']}"
            )
            if state["status"] not in ("PAUSED_QUOTA", "BLOCKED"):
                state["status"] = "IN_PROGRESS"
        elif not pending_ids and state["status"] == "COMPLETED":
            state["active_task"] = None
            state["active_task_dependencies"] = []

        self.write_state(state)
        self.append_log(
            "STARTUP_RECONCILIATION",
            f"Charter={len(mission_charter)}B, Checkpoint={checkpoint['checkpoint_id']}, "
            f"Git={git_state['branch']}@{git_state['commit'][:10]}, "
            f"Done={len(done_ids)}, Pending={len(pending_ids)}, Active={state['active_task']}",
        )
        return {
            "reconciled": True,
            "checkpoint_id": checkpoint["checkpoint_id"],
            "git": git_state,
            "active_task": state["active_task"],
            "current_phase": state["current_phase"],
            "completed_count": len(done_ids),
            "pending_count": len(pending_ids),
            "status": state["status"],
        }

    def start_task(self, task_id: str) -> Dict[str, Any]:
        backlog = self.read_backlog()
        state = self.read_state()
        target = None
        for task in backlog["tasks"]:
            if task["id"] == task_id:
                task["status"] = "IMPLEMENTATION"
                target = task
                break
        if target is None:
            raise KeyError(f"Unknown task_id: {task_id}")

        self.write_backlog(backlog)
        state["current_phase"] = target["phase"]
        state["active_task"] = target["id"]
        state["active_task_dependencies"] = target["dependencies"]
        state["assigned_agent"] = target["role"]
        state["status"] = "IN_PROGRESS"
        state["next_executable_action"] = f"Implement and verify {target['id']}: {target['title']}"
        self.write_state(state)
        self.append_log("TASK_STARTED", f"{target['id']} ({target['title']})", role=target["role"])
        return state

    def transition_task(self, task_id: str, new_status: str, feature_summary: Optional[str] = None) -> Dict[str, Any]:
        backlog = self.read_backlog()
        state = self.read_state()
        target = None
        for task in backlog["tasks"]:
            if task["id"] == task_id:
                task["status"] = new_status
                target = task
                break
        if target is None:
            raise KeyError(f"Unknown task_id: {task_id}")

        self.write_backlog(backlog)
        done_ids = [t["id"] for t in backlog["tasks"] if t["status"] == "DONE"]
        pending_ids = [t["id"] for t in backlog["tasks"] if t["status"] != "DONE"]
        state["completed_tasks"] = done_ids
        state["pending_tasks"] = pending_ids

        if feature_summary and feature_summary not in state["implemented_features"]:
            state["implemented_features"].append(feature_summary)

        if new_status == "DONE":
            done_set = set(done_ids)
            nxt = next(
                (
                    t
                    for t in backlog["tasks"]
                    if t["status"] != "DONE" and all(d in done_set for d in t["dependencies"])
                ),
                None,
            )
            if nxt:
                state["active_task"] = nxt["id"]
                state["active_task_dependencies"] = nxt["dependencies"]
                state["assigned_agent"] = nxt["role"]
                state["current_phase"] = nxt["phase"]
                state["next_executable_action"] = f"Start {nxt['id']}: {nxt['title']}"
            else:
                state["active_task"] = None
                state["active_task_dependencies"] = []
                state["next_executable_action"] = "Verify final Definition of Done"

        self.write_state(state)
        self.append_log(
            f"TASK_{new_status}",
            f"{target['id']} -> {new_status}" + (f" | {feature_summary}" if feature_summary else ""),
            role=target["role"],
        )
        return state

    def record_test_result(
        self,
        suite_name: str,
        passed: bool,
        total: int,
        failures: int = 0,
        duration_ms: int = 0,
        details: str = "",
    ) -> Dict[str, Any]:
        state = self.read_state()
        now = utc_now_iso()
        state["test_results"]["last_run_at"] = now
        state["test_results"]["suites"][suite_name] = {
            "passed": passed,
            "total": total,
            "failures": failures,
            "duration_ms": duration_ms,
            "details": details,
            "timestamp": now,
        }
        self.write_state(state)
        self.append_log(
            "TEST_EXECUTION",
            f"Suite={suite_name}, Passed={passed}, Total={total}, Failures={failures}, Duration={duration_ms}ms",
            role="QA Automation Agent",
        )
        return state

    def create_checkpoint(
        self,
        checkpoint_id: str,
        phase: str,
        summary: str,
        completed_task_id: Optional[str] = None,
        commit_changes: bool = True,
    ) -> Dict[str, Any]:
        existing = self.read_checkpoint() if self.checkpoint_path.exists() else {"history": []}
        history: List[Dict[str, Any]] = list(existing.get("history", []))
        if "checkpoint_id" in existing:
            snap = {k: v for k, v in existing.items() if k != "history"}
            history.append(snap)
            history = history[-30:]

        # First update state and checkpoint metadata, then commit cleanly if requested
        git_before = self.git.inspect_state()
        cp = {
            "checkpoint_id": checkpoint_id,
            "phase": phase,
            "completed_task_id": completed_task_id,
            "git_commit": git_before["commit"],
            "git_branch": git_before["branch"],
            "verified": True,
            "summary": summary,
            "resume_command": "./scripts/resume-mission.sh",
            "created_at": utc_now_iso(),
            "history": history,
        }
        self.write_checkpoint(cp)
        self.append_log("CHECKPOINT_CREATED", f"{checkpoint_id}: {summary}")

        if commit_changes:
            commit_hash = self.git.checkpoint_commit(f"chore(checkpoint): {checkpoint_id} - {summary}")
            if commit_hash:
                cp["git_commit"] = commit_hash
                self.write_checkpoint(cp)
                state = self.read_state()
                self.write_state(state)

        return cp
