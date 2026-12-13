"""External local supervisor for autonomous mission execution and recovery via official Antigravity CLI (agy).

Supports:
- Exclusive PID flock (.mission/supervisor.lock) preventing duplicate concurrent execution.
- Official `agy usage --json` inspection for remaining quota fraction and ISO-8601 reset_time.
- Official `agy --print` / `--resume <conversation_id>` / `--continue` with `--output-format json`.
- Classification distinguishing QUOTA_LIMIT from AUTH_ERROR, CONFIG_ERROR, NETWORK_ERROR, PERMISSION_ERROR, and PROCESS_INTERRUPT.
- Exact quota reset_time waiting or bounded exponential backoff when reset_time is unknown.
- Clean completion detection when `.mission/STATE.json` reaches `COMPLETED`.
"""
from __future__ import annotations

import argparse
import fcntl
import json
import math
import os
import shutil
import signal
import subprocess
import sys
import time
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Dict, Optional, Tuple

from harness.tools.state_manager import MissionStateManager, utc_now_iso


QUOTA_KEYWORDS = (
    "quota",
    "rate limit",
    "resource_exhausted",
    "429",
    "usage limit",
    "too many requests",
    "limit remaining\t0%",
)
AUTH_KEYWORDS = (
    "unauthenticated",
    "unauthorized",
    "401",
    "invalid credentials",
    "login required",
    "authentication failed",
)
PERMISSION_KEYWORDS = (
    "permission denied",
    "403",
    "forbidden",
    "eacces",
    "read-only file system",
)
CONFIG_KEYWORDS = (
    "unknown flag",
    "invalid model",
    "invalid argument",
    "flag provided but not defined",
    "configuration error",
)
NETWORK_KEYWORDS = (
    "connection refused",
    "connection reset",
    "temporary failure in name resolution",
    "network is unreachable",
    "deadline exceeded",
    "502",
    "503",
    "504",
    "dial tcp",
)


class DuplicateMissionError(RuntimeError):
    """Raised when another supervisor instance already holds .mission/supervisor.lock."""


def classify_failure(returncode: int, output_text: str, quota_info: Dict[str, Any]) -> str:
    lowered = output_text.lower()
    if returncode in (130, 143, -signal.SIGINT, -signal.SIGTERM):
        return "PROCESS_INTERRUPT"
    if quota_info.get("status") == "EXHAUSTED" or any(k in lowered for k in QUOTA_KEYWORDS):
        return "QUOTA_LIMIT"
    if any(k in lowered for k in AUTH_KEYWORDS):
        return "AUTH_ERROR"
    if any(k in lowered for k in CONFIG_KEYWORDS):
        return "CONFIG_ERROR"
    if any(k in lowered for k in PERMISSION_KEYWORDS):
        return "PERMISSION_ERROR"
    if any(k in lowered for k in NETWORK_KEYWORDS):
        return "NETWORK_ERROR"
    return "EXECUTION_ERROR"


def compute_wait_seconds(
    reset_time_iso: Optional[str],
    attempt: int,
    base_backoff: int = 15,
    max_backoff: int = 900,
    now_dt: Optional[datetime] = None,
) -> int:
    """Respect exact reset_time when known; otherwise use bounded exponential backoff."""
    now = now_dt or datetime.now(timezone.utc)
    if reset_time_iso:
        try:
            normalized = reset_time_iso.replace("Z", "+00:00")
            reset_dt = datetime.fromisoformat(normalized)
            delta = math.ceil((reset_dt - now).total_seconds()) + 5
            if delta > 0:
                return delta
        except ValueError:
            pass
    exp = base_backoff * (2 ** max(0, attempt - 1))
    return int(min(exp, max_backoff))


class MissionSupervisor:
    def __init__(
        self,
        workspace_root: Path,
        model: Optional[str] = None,
        max_retries: int = 8,
        base_backoff_seconds: int = 15,
        max_backoff_seconds: int = 900,
    ) -> None:
        self.workspace_root = workspace_root.resolve()
        self.state_mgr = MissionStateManager(self.workspace_root)
        self.lock_path = self.workspace_root / ".mission" / "supervisor.lock"
        self.model = model
        self.max_retries = max_retries
        self.base_backoff = base_backoff_seconds
        self.max_backoff = max_backoff_seconds
        self._lock_fh: Optional[Any] = None

    def acquire_lock(self) -> None:
        self.lock_path.parent.mkdir(parents=True, exist_ok=True)
        fh = self.lock_path.open("w", encoding="utf-8")
        try:
            fcntl.flock(fh.fileno(), fcntl.LOCK_EX | fcntl.LOCK_NB)
        except BlockingIOError as exc:
            fh.close()
            raise DuplicateMissionError(
                f"Another mission supervisor is already active (lock: {self.lock_path})"
            ) from exc
        fh.write(json.dumps({"pid": os.getpid(), "started_at": utc_now_iso()}) + "\n")
        fh.flush()
        self._lock_fh = fh

    def release_lock(self) -> None:
        if self._lock_fh is not None:
            try:
                fcntl.flock(self._lock_fh.fileno(), fcntl.LOCK_UN)
            except OSError:
                pass
            self._lock_fh.close()
            self._lock_fh = None
        if self.lock_path.exists():
            self.lock_path.unlink(missing_ok=True)

    def inspect_quota(self, group_filter: str = "Gemini") -> Dict[str, Any]:
        """Invoke official `agy usage --json` to read remaining quota and reset_time."""
        agy_bin = shutil.which("agy")
        now_iso = utc_now_iso()
        if not agy_bin:
            return {
                "status": "UNKNOWN",
                "remaining_fraction": None,
                "reset_time": None,
                "last_checked_at": now_iso,
            }

        try:
            proc = subprocess.run(
                [agy_bin, "usage", "--json"],
                cwd=str(self.workspace_root),
                capture_output=True,
                text=True,
                timeout=20,
            )
            if proc.returncode != 0:
                return {
                    "status": "UNKNOWN",
                    "remaining_fraction": None,
                    "reset_time": None,
                    "last_checked_at": now_iso,
                }
            payload = json.loads(proc.stdout.strip().splitlines()[-1])
            groups = payload.get("command", {}).get("data", {}).get("groups", [])
            min_remaining: Optional[float] = None
            binding_reset: Optional[str] = None
            for grp in groups:
                if group_filter.lower() not in grp.get("name", "").lower():
                    continue
                for bucket in grp.get("buckets", []):
                    rem = bucket.get("remaining_fraction")
                    if isinstance(rem, (int, float)):
                        if min_remaining is None or rem < min_remaining:
                            min_remaining = float(rem)
                            binding_reset = bucket.get("reset_time")

            if min_remaining is None:
                status = "UNKNOWN"
            elif min_remaining <= 0.005:
                status = "EXHAUSTED"
            elif min_remaining <= 0.10:
                status = "WARNING"
            else:
                status = "OK"

            return {
                "status": status,
                "remaining_fraction": min_remaining,
                "reset_time": binding_reset,
                "last_checked_at": now_iso,
            }
        except Exception:  # noqa: BLE001
            return {
                "status": "UNKNOWN",
                "remaining_fraction": None,
                "reset_time": None,
                "last_checked_at": now_iso,
            }

    def build_resume_prompt(self, reconciliation: Dict[str, Any]) -> str:
        return (
            "Resume the PulseRoute AI autonomous mission from the persisted checkpoint. "
            f"Current phase: {reconciliation['current_phase']}. "
            f"Active task: {reconciliation['active_task']}. "
            "Follow the 7-step startup reconciliation in .mission/RECOVERY.md, "
            "do not restart completed tasks, execute and verify pending tasks, "
            "update .mission/STATE.json and .mission/CHECKPOINT.json atomically, "
            "and continue until Definition of Done is satisfied."
        )

    def build_agy_command(self, prompt: str, conversation_id: Optional[str]) -> list[str]:
        agy_bin = shutil.which("agy")
        if not agy_bin:
            raise RuntimeError("Official 'agy' CLI binary not found on PATH")
        cmd = [
            agy_bin,
            "--print",
            "--output-format",
            "json",
            "--mode",
            "auto",
        ]
        if self.model:
            cmd.extend(["--model", self.model])
        if conversation_id:
            cmd.extend(["--resume", conversation_id])
        cmd.append(prompt)
        return cmd

    def run_supervision_loop(
        self,
        dry_run: bool = False,
        simulate_error: Optional[str] = None,
    ) -> Tuple[int, Dict[str, Any]]:
        self.acquire_lock()
        try:
            rec = self.state_mgr.reconcile_startup()
            state = self.state_mgr.read_state()
            quota = self.inspect_quota()
            state["usage_limit"] = quota
            self.state_mgr.write_state(state)

            if state["status"] == "COMPLETED":
                self.state_mgr.append_log(
                    "SUPERVISOR_COMPLETE", "Mission already marked COMPLETED; exiting cleanly."
                )
                return 0, {"status": "COMPLETED", "reconciliation": rec, "quota": quota}

            prompt = self.build_resume_prompt(rec)
            if dry_run:
                cmd_preview = self.build_agy_command(prompt, state.get("conversation_id"))
                return 0, {
                    "status": "DRY_RUN_READY",
                    "reconciliation": rec,
                    "quota": quota,
                    "command_preview": cmd_preview,
                }

            attempt = 0
            while attempt < self.max_retries:
                attempt += 1
                state = self.state_mgr.read_state()
                if state["status"] == "COMPLETED":
                    return 0, {"status": "COMPLETED", "attempts": attempt - 1}

                if simulate_error:
                    sim_quota = (
                        {"status": "EXHAUSTED", "remaining_fraction": 0.0, "reset_time": None, "last_checked_at": utc_now_iso()}
                        if "quota" in simulate_error.lower()
                        else quota
                    )
                    rc = 1
                    raw_out = simulate_error
                    quota = sim_quota
                else:
                    cmd = self.build_agy_command(prompt, state.get("conversation_id"))
                    proc = subprocess.run(
                        cmd,
                        cwd=str(self.workspace_root),
                        capture_output=True,
                        text=True,
                    )
                    rc = proc.returncode
                    raw_out = (proc.stdout or "") + "\n" + (proc.stderr or "")
                    try:
                        parsed = json.loads((proc.stdout or "").strip().splitlines()[-1])
                        conv_id = parsed.get("conversation_id")
                        if conv_id:
                            state = self.state_mgr.read_state()
                            state["conversation_id"] = conv_id
                            self.state_mgr.write_state(state)
                    except Exception:  # noqa: BLE001
                        pass
                    quota = self.inspect_quota()

                state = self.state_mgr.read_state()
                state["usage_limit"] = quota

                if rc == 0 and state["status"] == "COMPLETED":
                    self.state_mgr.write_state(state)
                    return 0, {"status": "COMPLETED", "attempts": attempt}

                category = classify_failure(rc, raw_out, quota)
                wait_s = compute_wait_seconds(
                    quota.get("reset_time") if category == "QUOTA_LIMIT" else None,
                    attempt=attempt,
                    base_backoff=self.base_backoff,
                    max_backoff=self.max_backoff,
                )

                retry_record = {
                    "attempt": attempt,
                    "timestamp": utc_now_iso(),
                    "returncode": rc,
                    "category": category,
                    "wait_seconds": wait_s,
                    "reset_time": quota.get("reset_time"),
                }
                state["retry_history"].append(retry_record)

                # Fatal non-retriable categories: never evade or spin on auth/config/permission failures
                if category in ("AUTH_ERROR", "CONFIG_ERROR", "PERMISSION_ERROR"):
                    state["status"] = "BLOCKED"
                    state["blockers"].append(
                        {
                            "category": category,
                            "detail": raw_out.strip()[:400],
                            "timestamp": utc_now_iso(),
                        }
                    )
                    self.state_mgr.write_state(state)
                    self.state_mgr.append_log(
                        "SUPERVISOR_FATAL_BLOCKER",
                        f"Stopped due to non-retriable {category}: {raw_out.strip()[:200]}",
                    )
                    return 2, {"status": "BLOCKED", "category": category, "retry": retry_record}

                if category == "QUOTA_LIMIT":
                    state["status"] = "PAUSED_QUOTA"
                self.state_mgr.write_state(state)
                self.state_mgr.append_log(
                    "SUPERVISOR_RETRY_SCHEDULED",
                    f"Attempt={attempt}/{self.max_retries}, Category={category}, Wait={wait_s}s",
                )

                if simulate_error:
                    return 3, {
                        "status": state["status"],
                        "category": category,
                        "scheduled_wait_seconds": wait_s,
                        "retry": retry_record,
                    }

                time.sleep(wait_s)
                rec = self.state_mgr.reconcile_startup()
                prompt = self.build_resume_prompt(rec)

            return 1, {"status": "MAX_RETRIES_EXCEEDED", "attempts": attempt}
        finally:
            self.release_lock()


def main(argv: Optional[list[str]] = None) -> int:
    parser = argparse.ArgumentParser(description="PulseRoute AI Mission Supervisor")
    parser.add_argument("--workspace", default=".", help="Workspace root directory")
    parser.add_argument("--model", default=None, help="Optional agy model override")
    parser.add_argument("--max-retries", type=int, default=8)
    parser.add_argument("--dry-run", action="store_true", help="Reconcile, inspect quota, and print command without launching nested agy")
    parser.add_argument("--check-quota", action="store_true", help="Inspect quota via agy usage --json and update STATE.json")
    parser.add_argument("--daemon-watchdog", action="store_true", help="Run background quota and heartbeat watchdog that auto-resumes via agy only if active session stalls or hits quota")
    parser.add_argument("--poll-seconds", type=int, default=60, help="Watchdog poll interval in seconds")
    parser.add_argument("--simulate-error", default=None, help="Simulate an error response for recovery verification")
    args = parser.parse_args(argv)

    ws = Path(args.workspace).resolve()
    sup = MissionSupervisor(ws, model=args.model, max_retries=args.max_retries)

    if args.daemon_watchdog:
        sup.acquire_lock()
        mgr = MissionStateManager(ws)
        mgr.append_log("SUPERVISOR_WATCHDOG_STARTED", f"PID={os.getpid()} monitoring quota and mission heartbeat")
        try:
            while True:
                st = mgr.read_state()
                if st["status"] == "COMPLETED":
                    mgr.append_log("SUPERVISOR_WATCHDOG_EXIT", "Mission COMPLETED; stopping watchdog cleanly.")
                    return 0
                quota = sup.inspect_quota()
                # Check how long since STATE.json was updated by active session
                try:
                    last_upd = datetime.fromisoformat(st["updated_at"].replace("Z", "+00:00"))
                    idle_s = (datetime.now(timezone.utc) - last_upd).total_seconds()
                except Exception:
                    idle_s = 0.0
                if quota.get("status") == "EXHAUSTED":
                    wait_s = compute_wait_seconds(quota.get("reset_time"), attempt=1)
                    st["status"] = "PAUSED_QUOTA"
                    st["usage_limit"] = quota
                    mgr.write_state(st)
                    mgr.append_log("SUPERVISOR_QUOTA_WAIT", f"Quota exhausted; sleeping {wait_s}s until reset_time={quota.get('reset_time')}")
                    time.sleep(wait_s)
                    # Release lock before delegating to full resume loop
                    sup.release_lock()
                    code, _ = sup.run_supervision_loop()
                    return code
                if idle_s > 600 and st["status"] == "IN_PROGRESS":
                    mgr.append_log("SUPERVISOR_IDLE_RECOVERY", f"Session idle for {int(idle_s)}s; launching agy resume")
                    sup.release_lock()
                    code, _ = sup.run_supervision_loop()
                    return code
                time.sleep(max(10, args.poll_seconds))
        finally:
            sup.release_lock()

    if args.check_quota:
        quota = sup.inspect_quota()
        mgr = MissionStateManager(ws)
        st = mgr.read_state()
        st["usage_limit"] = quota
        mgr.write_state(st)
        print(json.dumps(quota, indent=2))
        return 0

    code, summary = sup.run_supervision_loop(
        dry_run=args.dry_run,
        simulate_error=args.simulate_error,
    )
    print(json.dumps(summary, indent=2))
    return code


if __name__ == "__main__":
    sys.exit(main())
