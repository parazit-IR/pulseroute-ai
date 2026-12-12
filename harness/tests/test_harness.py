"""Unit and recovery tests for the PulseRoute AI Engineering Harness and Supervisor."""
from __future__ import annotations

import json
import shutil
import subprocess
import tempfile
import unittest
from datetime import datetime, timedelta, timezone
from pathlib import Path

from harness.adapters.command_adapter import CommandAdapter, WorkspaceBoundaryError
from harness.adapters.security_scanner import SecurityScanner
from harness.contracts.schemas import SchemaValidationError
from harness.tools.mission_supervisor import (
    DuplicateMissionError,
    MissionSupervisor,
    classify_failure,
    compute_wait_seconds,
)
from harness.tools.state_manager import MissionStateManager, atomic_write_json


REPO_ROOT = Path(__file__).resolve().parents[2]


class HarnessAndRecoveryTests(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp_dir = Path(tempfile.mkdtemp(prefix="pulseroute_harness_test_"))
        subprocess.run(["git", "init", "-b", "main", str(self.tmp_dir)], check=True, capture_output=True)
        subprocess.run(["git", "config", "user.name", "Test Bot"], cwd=self.tmp_dir, check=True)
        subprocess.run(["git", "config", "user.email", "test@pulseroute.local"], cwd=self.tmp_dir, check=True)

        # Copy schemas into temp workspace
        src_schemas = REPO_ROOT / ".mission" / "schemas"
        dst_schemas = self.tmp_dir / ".mission" / "schemas"
        shutil.copytree(src_schemas, dst_schemas)

        (self.tmp_dir / ".mission" / "MISSION.md").write_text("# Test Mission\n", encoding="utf-8")
        (self.tmp_dir / ".env.example").write_text("APP_ALLOW_EXTERNAL_NETWORK=false\n", encoding="utf-8")

        self.mgr = MissionStateManager(self.tmp_dir)
        self._seed_valid_files()

    def tearDown(self) -> None:
        shutil.rmtree(self.tmp_dir, ignore_errors=True)

    def _seed_valid_files(self) -> None:
        backlog = {
            "mission_id": "test-mission",
            "updated_at": "2026-12-12T14:00:00+00:00",
            "tasks": [
                {
                    "id": "T-001",
                    "phase": "PHASE_0",
                    "title": "Bootstrap workspace",
                    "role": "Mission Orchestrator",
                    "status": "DONE",
                    "dependencies": [],
                    "acceptance_criteria": ["Workspace initialized"],
                    "verification_command": "true",
                },
                {
                    "id": "T-002",
                    "phase": "PHASE_1",
                    "title": "Create provider contracts",
                    "role": "Software Architect Agent",
                    "status": "READY",
                    "dependencies": ["T-001"],
                    "acceptance_criteria": ["Ports defined"],
                    "verification_command": "true",
                },
            ],
        }
        self.mgr.write_backlog(backlog)

        checkpoint = {
            "checkpoint_id": "CP-000",
            "phase": "PHASE_0",
            "completed_task_id": "T-001",
            "git_commit": "UNCOMMITTED",
            "git_branch": "main",
            "verified": True,
            "summary": "Initial test checkpoint",
            "resume_command": "./scripts/resume-mission.sh",
            "created_at": "2026-12-12T14:00:00+00:00",
            "history": [],
        }
        self.mgr.write_checkpoint(checkpoint)

        state = {
            "mission_id": "test-mission",
            "version": "1.0.0",
            "status": "IN_PROGRESS",
            "current_phase": "PHASE_0",
            "active_task": "T-001",
            "active_task_dependencies": [],
            "assigned_agent": "Mission Orchestrator",
            "completed_tasks": ["T-001"],
            "pending_tasks": ["T-002"],
            "git": self.mgr.git.inspect_state(),
            "implemented_features": ["Bootstrap"],
            "test_results": {"last_run_at": None, "suites": {}},
            "known_defects": [],
            "blockers": [],
            "retry_history": [],
            "next_executable_action": "Start T-002",
            "usage_limit": {
                "status": "OK",
                "remaining_fraction": 0.9,
                "reset_time": None,
                "last_checked_at": "2026-12-12T14:00:00+00:00",
            },
            "conversation_id": None,
            "updated_at": "2026-12-12T14:00:00+00:00",
        }
        self.mgr.write_state(state)

    def test_atomic_write_rejects_invalid_schema_without_corrupting_file(self) -> None:
        before = self.mgr.read_state()
        bad_state = dict(before)
        bad_state["status"] = "NOT_A_VALID_ENUM"
        with self.assertRaises(SchemaValidationError):
            atomic_write_json(
                self.mgr.state_path,
                bad_state,
                self.mgr.validator.validate_state,
            )
        after = self.mgr.read_state()
        self.assertEqual(after["status"], "IN_PROGRESS")

    def test_startup_reconciliation_advances_to_next_ready_task(self) -> None:
        rec = self.mgr.reconcile_startup()
        self.assertTrue(rec["reconciled"])
        self.assertEqual(rec["active_task"], "T-002")
        self.assertEqual(rec["current_phase"], "PHASE_1")
        self.assertEqual(rec["completed_count"], 1)
        self.assertEqual(rec["pending_count"], 1)

    def test_checkpoint_creates_git_commit_and_records_history(self) -> None:
        cp = self.mgr.create_checkpoint(
            checkpoint_id="CP-001",
            phase="PHASE_1",
            summary="Verified Phase 1 contracts",
            completed_task_id="T-001",
            commit_changes=True,
        )
        self.assertNotEqual(cp["git_commit"], "UNCOMMITTED")
        self.assertEqual(len(cp["history"]), 1)
        self.assertEqual(cp["history"][0]["checkpoint_id"], "CP-000")

    def test_supervisor_prevents_duplicate_concurrent_execution(self) -> None:
        sup1 = MissionSupervisor(self.tmp_dir)
        sup2 = MissionSupervisor(self.tmp_dir)
        sup1.acquire_lock()
        try:
            with self.assertRaises(DuplicateMissionError):
                sup2.acquire_lock()
        finally:
            sup1.release_lock()

    def test_error_classification_distinguishes_quota_auth_config_network_permission(self) -> None:
        ok_q = {"status": "OK"}
        ex_q = {"status": "EXHAUSTED"}
        self.assertEqual(classify_failure(1, "HTTP 429 RESOURCE_EXHAUSTED: rate limit", ok_q), "QUOTA_LIMIT")
        self.assertEqual(classify_failure(1, "normal output", ex_q), "QUOTA_LIMIT")
        self.assertEqual(classify_failure(1, "401 Unauthorized: login required", ok_q), "AUTH_ERROR")
        self.assertEqual(classify_failure(2, "unknown flag: --nonexistent", ok_q), "CONFIG_ERROR")
        self.assertEqual(classify_failure(1, "dial tcp: connection refused", ok_q), "NETWORK_ERROR")
        self.assertEqual(classify_failure(1, "open /etc/shadow: permission denied", ok_q), "PERMISSION_ERROR")
        self.assertEqual(classify_failure(130, "", ok_q), "PROCESS_INTERRUPT")

    def test_compute_wait_seconds_respects_reset_time_and_bounded_backoff(self) -> None:
        now = datetime(2026, 12, 12, 14, 0, 0, tzinfo=timezone.utc)
        reset_iso = (now + timedelta(seconds=120)).isoformat().replace("+00:00", "Z")
        self.assertEqual(compute_wait_seconds(reset_iso, attempt=1, now_dt=now), 125)
        # Unknown reset time uses bounded exponential backoff
        self.assertEqual(compute_wait_seconds(None, attempt=1, base_backoff=10, max_backoff=60, now_dt=now), 10)
        self.assertEqual(compute_wait_seconds(None, attempt=3, base_backoff=10, max_backoff=60, now_dt=now), 40)
        self.assertEqual(compute_wait_seconds(None, attempt=8, base_backoff=10, max_backoff=60, now_dt=now), 60)

    def test_supervisor_simulated_quota_pause_and_auth_halt(self) -> None:
        sup = MissionSupervisor(self.tmp_dir, max_retries=2, base_backoff_seconds=10)
        rc_quota, out_quota = sup.run_supervision_loop(simulate_error="HTTP 429 quota exceeded")
        self.assertEqual(rc_quota, 3)
        self.assertEqual(out_quota["category"], "QUOTA_LIMIT")
        self.assertEqual(self.mgr.read_state()["status"], "PAUSED_QUOTA")

        rc_auth, out_auth = sup.run_supervision_loop(simulate_error="401 Unauthorized invalid credentials")
        self.assertEqual(rc_auth, 2)
        self.assertEqual(out_auth["category"], "AUTH_ERROR")
        self.assertEqual(self.mgr.read_state()["status"], "BLOCKED")

    def test_workspace_boundary_and_secret_redaction(self) -> None:
        cmd = CommandAdapter(REPO_ROOT)
        redacted = cmd.redact("Authorization: Bearer eyJhbGciOiJIUzI1NiJ9 and api_key='supersecret12345'")
        self.assertNotIn("eyJhbGciOiJIUzI1NiJ9", redacted)
        self.assertNotIn("supersecret12345", redacted)
        with self.assertRaises(WorkspaceBoundaryError):
            cmd.run(["ls"], cwd=Path("/etc"))

    def test_security_scanner_flags_exposed_keys(self) -> None:
        scanner = SecurityScanner(self.tmp_dir)
        clean = scanner.scan_workspace(persist=False)
        self.assertTrue(clean["passed"])

        leak_file = self.tmp_dir / "leak.txt"
        # Construct fake token dynamically so this test file itself stays secret-free
        fake_key = "sk-" + ("A1b2C3d4" * 5)
        leak_file.write_text(f"KEY={fake_key}\n", encoding="utf-8")
        dirty = scanner.scan_workspace(persist=False)
        self.assertFalse(dirty["passed"])
        self.assertEqual(dirty["critical_count"], 1)


if __name__ == "__main__":
    unittest.main()
