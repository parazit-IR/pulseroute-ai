# Autonomous Mission Recovery Runbook

## 1. Supported Recovery Scenarios
The PulseRoute AI mission execution system and external supervisor (`harness/tools/mission_supervisor.py`)
handle recovery across:
1. **Usage / Quota Limits**: Queries `agy usage --json`, detects `remaining_fraction <= 0.005` or HTTP 429 / `RESOURCE_EXHAUSTED`, transitions state to `PAUSED_QUOTA`, sleeps until exact ISO-8601 `reset_time` (+5s safety buffer) or uses bounded exponential backoff if unknown, then resumes via `agy --print --resume <conversation_id>`.
2. **Context-Window Exhaustion / Terminal Closure / Agent Crash / Machine Restart**: All task progress, git commits, test suites, and checkpoints are atomically persisted via `fsync` + `os.replace` to `.mission/STATE.json`, `.mission/BACKLOG.json`, and `.mission/CHECKPOINT.json`.
3. **Duplicate Process Protection**: `.mission/supervisor.lock` uses `fcntl.flock(LOCK_EX | LOCK_NB)` so two supervisors cannot corrupt the workspace concurrently.
4. **Non-Retriable Safety Stops**: Distinguishes `AUTH_ERROR`, `CONFIG_ERROR`, and `PERMISSION_ERROR` from `QUOTA_LIMIT` and `NETWORK_ERROR`, halting immediately without credential rotation or rate-limit evasion.

## 2. One-Command Recovery Operations
```bash
# Inspect reconciled mission status and quota
./scripts/mission-status.sh

# Run 7-step startup reconciliation and verify workspace integrity
./scripts/recovery.sh

# Create a verified atomic checkpoint and incremental Git commit
./scripts/checkpoint.sh CP-XXX PHASE_X "Summary of verified milestone"

# Resume autonomous execution under local supervisor
./scripts/resume-mission.sh
```
