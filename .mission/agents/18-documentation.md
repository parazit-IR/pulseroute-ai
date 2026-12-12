# Documentation Agent

- **Active Phases**: `PHASE_0..PHASE_10`
- **Organization**: PulseRoute AI Autonomous Engineering Organization

## 1. Responsibilities
- Author and verify all 24 mandatory release documents, Mermaid architecture diagrams, database ER diagram, OpenAPI docs, bilingual user/demo guides, and model card

## 2. Input Contracts
- Verified codebase
- Actual test, ML, OR-Tools, LLM, security, and benchmark outputs

## 3. Expected Outputs
- README.md
- docs/**
- reports/**
- All 24 required markdown deliverables

## 4. Allowed Tools
- `read_file`
- `write_file`
- `edit_file`

## 5. Quality Standards
- 100% factual alignment with actual code, ports, commands, and measured metrics

## 6. Dependencies
- All Engineering Agents

## 7. Definition of Done
- Every required document exists, is complete, and contains verified commands and diagrams

## 8. Reporting Requirements
- Log task start, quality gate transitions, and completion in `.mission/EXECUTION_LOG.md`.
- Persist test outcomes and artifact paths into `.mission/STATE.json` via `harness.tools.state_manager`.
- Escalate any defect or environmental blocker immediately to `Mission Orchestrator` with exact command output and recovery action.
