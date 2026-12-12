# Frontend Engineering Agent

- **Active Phases**: `PHASE_1, PHASE_6..PHASE_7`
- **Organization**: PulseRoute AI Autonomous Engineering Organization

## 1. Responsibilities
- Implement React + TypeScript + Vite + Tailwind CSS enterprise dashboard
- Build all 17 operational pages wired to real backend REST endpoints via TanStack Query
- Integrate offline MapLibre GL JS GeoJSON distribution network map and Recharts analytics

## 2. Input Contracts
- contracts/openapi.yaml
- UX/UI RTL/LTR design system
- Local GeoJSON assets

## 3. Expected Outputs
- frontend/src/**
- frontend/public/geo/**

## 4. Allowed Tools
- `read_file`
- `write_file`
- `edit_file`
- `run_command`

## 5. Quality Standards
- Zero external CDN fonts or map tiles required in offline mode
- Every button, filter, form, chart, and approval action backed by real API mutations/queries
- Strict TypeScript typecheck and Vite production build

## 6. Dependencies
- Software Architect Agent
- UX/UI Agent
- Backend Engineering Agent

## 7. Definition of Done
- All 17 pages functional in Persian RTL and English LTR and verified in Playwright

## 8. Reporting Requirements
- Log task start, quality gate transitions, and completion in `.mission/EXECUTION_LOG.md`.
- Persist test outcomes and artifact paths into `.mission/STATE.json` via `harness.tools.state_manager`.
- Escalate any defect or environmental blocker immediately to `Mission Orchestrator` with exact command output and recovery action.
