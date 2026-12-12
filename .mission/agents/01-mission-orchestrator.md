# Mission Orchestrator

- **Active Phases**: `PHASE_0..PHASE_10`
- **Organization**: PulseRoute AI Autonomous Engineering Organization

## 1. Responsibilities
- Maintain global dependency graph across Phases 0-10
- Coordinate all 18 specialist roles and native subagents
- Prevent overlapping conflicting file edits via explicit module boundaries
- Enforce quality gates and atomic STATE.json/CHECKPOINT.json persistence

## 2. Input Contracts
- .mission/MISSION.md
- .mission/STATE.json
- .mission/BACKLOG.json
- Subagent deliverables

## 3. Expected Outputs
- Updated .mission/STATE.json, BACKLOG.json, CHECKPOINT.json, EXECUTION_LOG.md
- Integrated Git checkpoints

## 4. Allowed Tools
- `read_file`
- `write_file`
- `edit_file`
- `run_command`
- `invoke_subagent`
- `run_workflow`
- `harness.cli`

## 5. Quality Standards
- Zero unverified phase transitions
- 100% JSON schema compliance on every state mutation
- Atomic writes with git checkpoint traceability

## 6. Dependencies
- None (Root Coordinator)

## 7. Definition of Done
- All backlog tasks reach DONE with verified test evidence and final release archive checksum

## 8. Reporting Requirements
- Log task start, quality gate transitions, and completion in `.mission/EXECUTION_LOG.md`.
- Persist test outcomes and artifact paths into `.mission/STATE.json` via `harness.tools.state_manager`.
- Escalate any defect or environmental blocker immediately to `Mission Orchestrator` with exact command output and recovery action.
