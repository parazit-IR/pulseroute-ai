"""Unified CLI entry point for the PulseRoute AI Local Engineering Harness."""
from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path
from typing import Optional

from harness.adapters.security_scanner import SecurityScanner
from harness.adapters.service_health_adapter import ServiceHealthAdapter
from harness.capabilities.detector import CapabilityDetector
from harness.tools.state_manager import MissionStateManager
from harness.workflows.runner import WorkflowRunner


def main(argv: Optional[list[str]] = None) -> int:
    parser = argparse.ArgumentParser(description="PulseRoute AI Engineering Harness CLI")
    parser.add_argument("--workspace", default=".", help="Workspace root path")
    sub = parser.add_subparsers(dest="subcommand", required=True)

    sub.add_parser("capabilities", help="Detect installed tools and hardware capabilities")
    sub.add_parser("status", help="Display current mission status and schema validity")
    sub.add_parser("reconcile", help="Execute 7-step startup reconciliation")
    sub.add_parser("health", help="Inspect runtime service health")
    sub.add_parser("security-scan", help="Run secret and sovereign configuration scan")

    cp_p = sub.add_parser("checkpoint", help="Create a verified mission checkpoint and git commit")
    cp_p.add_argument("--id", required=True, help="Checkpoint identifier (e.g. CP-001)")
    cp_p.add_argument("--phase", required=True, help="Phase identifier")
    cp_p.add_argument("--summary", required=True, help="Checkpoint summary")
    cp_p.add_argument("--task", default=None, help="Completed task ID")
    cp_p.add_argument("--no-commit", action="store_true", help="Skip git commit")

    task_p = sub.add_parser("task", help="Transition a task in BACKLOG.json and STATE.json")
    task_p.add_argument("--id", required=True, help="Task ID")
    task_p.add_argument("--status", required=True, help="Target status")
    task_p.add_argument("--feature", default=None, help="Implemented feature summary")

    wf_p = sub.add_parser("workflow", help="List or run engineering workflows")
    wf_p.add_argument("action", choices=["list", "run"])
    wf_p.add_argument("--name", default=None, help="Workflow name when action=run")

    args = parser.parse_args(argv)
    ws = Path(args.workspace).resolve()

    if args.subcommand == "capabilities":
        rep = CapabilityDetector(ws).detect(persist=True)
        print(json.dumps(rep.to_dict(), indent=2))
        return 0

    if args.subcommand == "status":
        mgr = MissionStateManager(ws)
        valid = mgr.validator.validate_all_files()
        state = mgr.read_state()
        checkpoint = mgr.read_checkpoint()
        summary = {
            "mission_id": state["mission_id"],
            "status": state["status"],
            "current_phase": state["current_phase"],
            "active_task": state["active_task"],
            "assigned_agent": state["assigned_agent"],
            "completed_tasks_count": len(state["completed_tasks"]),
            "pending_tasks_count": len(state["pending_tasks"]),
            "implemented_features_count": len(state["implemented_features"]),
            "last_checkpoint": checkpoint["checkpoint_id"],
            "git": state["git"],
            "usage_limit": state["usage_limit"],
            "schemas_valid": valid,
        }
        print(json.dumps(summary, indent=2))
        return 0

    if args.subcommand == "reconcile":
        rec = MissionStateManager(ws).reconcile_startup()
        print(json.dumps(rec, indent=2))
        return 0

    if args.subcommand == "health":
        res = ServiceHealthAdapter(ws).inspect_all()
        print(json.dumps(res, indent=2))
        return 0

    if args.subcommand == "security-scan":
        rep = SecurityScanner(ws).scan_workspace(persist=True)
        print(json.dumps(rep, indent=2))
        return 0 if rep["passed"] else 1

    if args.subcommand == "checkpoint":
        cp = MissionStateManager(ws).create_checkpoint(
            checkpoint_id=args.id,
            phase=args.phase,
            summary=args.summary,
            completed_task_id=args.task,
            commit_changes=not args.no_commit,
        )
        print(json.dumps(cp, indent=2))
        return 0

    if args.subcommand == "task":
        mgr = MissionStateManager(ws)
        if args.status == "IMPLEMENTATION":
            st = mgr.start_task(args.id)
        else:
            st = mgr.transition_task(args.id, args.status, feature_summary=args.feature)
        print(json.dumps({"active_task": st["active_task"], "current_phase": st["current_phase"]}, indent=2))
        return 0

    if args.subcommand == "workflow":
        runner = WorkflowRunner(ws)
        if args.action == "list":
            print(json.dumps(runner.list_workflows(), indent=2))
            return 0
        if not args.name:
            raise ValueError("--name is required for workflow run")
        print(json.dumps(runner.execute(args.name), indent=2))
        return 0

    return 1


if __name__ == "__main__":
    sys.exit(main())
