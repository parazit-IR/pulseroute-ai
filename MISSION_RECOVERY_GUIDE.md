# Autonomous Mission Recovery & Supervisor Guide (`MISSION_RECOVERY_GUIDE.md`)

## 1. Overview
PulseRoute AI includes a verified persistent mission state and local supervision system (`.mission/`, `harness/tools/state_manager.py`, `harness/tools/mission_supervisor.py`, and `scripts/*.sh`) built against the installed official **Antigravity CLI (`agy` v1.5.27/v1.5.30)**.

## 2. Persistent State Architecture (`.mission/`)
- `MISSION.md`: Mission charter, synthetic data rules, and verified host snapshot.
- `STATE.json`: Schema-validated (`state.schema.json`) operational state written atomically via `tempfile` + `os.fsync()` + `os.replace()`.
- `BACKLOG.json`: Schema-validated (`backlog.schema.json`) task dependency graph across Phases 0–10.
- `CHECKPOINT.json`: Schema-validated (`checkpoint.schema.json`) verified Git commit checkpoints and rollback/resume history.
- `EXECUTION_LOG.md`, `BLOCKERS.md`, `HANDOFF.md`, `RECOVERY.md`, `DECISIONS.md`.

## 3. Startup 7-Step Reconciliation
Every invocation of `scripts/resume-mission.sh` or `scripts/recovery.sh` executes `MissionStateManager.reconcile_startup()`:
1. Reads `.mission/MISSION.md`.
2. Reads and schema-validates `.mission/STATE.json` and `.mission/CHECKPOINT.json`.
3. Inspects actual Git branch, `HEAD` commit hash, and modified/untracked working tree status.
4. Reconciles completed and pending tasks in `STATE.json` against `BACKLOG.json`.
5. Inspects active tasks and recorded test execution suites.
6. Advances directly to the next unfinished task whose dependencies are `DONE`.
7. Never restarts completed phases.

## 4. Official `agy` External Local Supervisor
`harness/tools/mission_supervisor.py` (invoked by `scripts/run-mission.sh` and `scripts/resume-mission.sh`) uses only documented, verified `agy` flags:
- `agy usage --json`: Reads real-time `remaining_fraction` and ISO-8601 `reset_time` across model quota buckets.
- `agy --print --output-format json --mode auto --resume <conversation_id> "<prompt>"`: Resumes execution non-interactively.
- `fcntl.flock` on `.mission/supervisor.lock`: Prevents duplicate concurrent mission execution (`DuplicateMissionError`).
- **Failure Classification**:
  - `QUOTA_LIMIT`: Transitions state to `PAUSED_QUOTA`, sleeps until exact `reset_time` (+5s buffer) when present or applies bounded exponential backoff (`15s -> 30s -> ... -> 900s max`), then resumes from checkpoint.
  - `NETWORK_ERROR` / `PROCESS_INTERRUPT`: Applies bounded exponential backoff and reconciles before retrying.
  - `AUTH_ERROR` / `CONFIG_ERROR` / `PERMISSION_ERROR`: Immediately halts and records structured blocker in `STATE.json` without retrying or attempting rate-limit/credential evasion.
  - `COMPLETED`: Stops cleanly with exit code `0`.

## 5. Commands
```bash
./scripts/mission-status.sh   # Show reconciled phase, task, git, quota, and schema validity
./scripts/recovery.sh         # Run 7-step reconciliation + supervisor dry-run check
./scripts/checkpoint.sh CP-ID PHASE "Milestone summary"
./scripts/resume-mission.sh   # Launch supervised resume from last verified checkpoint
```
