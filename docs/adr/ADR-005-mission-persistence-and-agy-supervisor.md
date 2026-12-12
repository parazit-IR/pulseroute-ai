# ADR-005: Atomic Mission State Persistence and Official Antigravity Supervisor

- **Status**: Accepted
- **Date**: 2026-12-12
- **Owner**: Mission Orchestrator

## Context
Long-running autonomous engineering missions must survive usage limits, terminal closures, crashes, and restarts without corrupting mission tracking files or re-running completed phases.

## Decision
1. Persist `.mission/STATE.json`, `.mission/BACKLOG.json`, and `.mission/CHECKPOINT.json` exclusively via schema-validated temporary files flushed with `os.fsync` and swapped atomically with `os.replace`.
2. Leverage the installed official Antigravity CLI (`agy` v1.5.27) documented flags (`agy usage --json`, `agy --print --output-format json --mode auto --resume <conversation_id>`) inside `harness/tools/mission_supervisor.py`, guarded by `fcntl.flock` on `.mission/supervisor.lock`.
3. Respect exact ISO-8601 `reset_time` returned by `agy usage --json` when quota is exhausted, fallback to bounded exponential backoff when unknown, and immediately halt without retry on `AUTH_ERROR`, `CONFIG_ERROR`, or `PERMISSION_ERROR`.

## Consequences
- Verified one-command inspection (`./scripts/mission-status.sh`), reconciliation (`./scripts/recovery.sh`), checkpointing (`./scripts/checkpoint.sh`), and supervised resume (`./scripts/resume-mission.sh`).
