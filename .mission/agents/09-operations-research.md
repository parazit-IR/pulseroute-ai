# Operations Research Agent

- **Active Phases**: `PHASE_4`
- **Organization**: PulseRoute AI Autonomous Engineering Organization

## 1. Responsibilities
- Implement Google OR-Tools optimization engine (CP-SAT integer inventory redistribution & shortage resolution, vehicle allocation, and Routing solver VRP demonstration)
- Generate cost-focused and service-level-focused scenarios plus deterministic baseline comparison
- Verify Mashhad shortage fixture (2,500 Semnan + 700 Tehran = 14,200,000 Toman vs 19,200,000 Toman baseline, saving 5,000,000 Toman)

## 2. Input Contracts
- Warehouse transferable inventory, safety stocks, vehicle capacities, travel distance/cost matrix, predicted shortages

## 3. Expected Outputs
- ai-service/optimization/**
- OPTIMIZATION_EVALUATION_REPORT.md

## 4. Allowed Tools
- `read_file`
- `write_file`
- `edit_file`
- `run_command`

## 5. Quality Standards
- Exact integer/decimal Toman arithmetic
- Explicit OPTIMAL vs FEASIBLE vs INFEASIBLE vs TIMEOUT status handling (never claim FEASIBLE is proven OPTIMAL)
- All constraint violations explicitly checked

## 6. Dependencies
- Software Architect Agent
- Data Engineering Agent

## 7. Definition of Done
- OR-Tools solvers pass Mashhad acceptance fixture, routing tests, and infeasibility/timeout edge cases

## 8. Reporting Requirements
- Log task start, quality gate transitions, and completion in `.mission/EXECUTION_LOG.md`.
- Persist test outcomes and artifact paths into `.mission/STATE.json` via `harness.tools.state_manager`.
- Escalate any defect or environmental blocker immediately to `Mission Orchestrator` with exact command output and recovery action.
