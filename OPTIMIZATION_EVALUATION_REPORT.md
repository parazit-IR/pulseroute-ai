# PulseRoute AI — Operations Research & Optimization Evaluation Report

> Measured with Google OR-Tools CP-SAT & Routing Solver and stored in [optimization_evaluation.json](file:///home/jalalkamali/projects/pulseroute-ai/reports/optimization_evaluation.json).

## 1. Canonical Mashhad Shortage Acceptance Fixture
- **Problem**: Mashhad (`MSH`) faces a `3,200`-carton shortage of `PRD-001` (`on_hand=1,800`, `7d_demand=5,000`).
- **Eligible Sources**:
  - Semnan (`SMN`): `2,500` transferable cartons @ `4,000` Toman/carton (`675 km`, `9.5h` transit)
  - Tehran (`THR`): `4,500` transferable cartons @ `6,000` Toman/carton (`895 km`, `11.5h` transit)
- **OR-Tools CP-SAT Result**:
  - **Solver Status**: `OPTIMAL` (`proven_optimal: true`)
  - **Solve Time**: `22.72 ms`
  - **Optimal Allocation**:
    - `2,500` cartons from **Semnan (`SMN`)** -> `10,000,000 Toman` (3 vehicles)
    - `700` cartons from **Tehran (`THR`)** -> `4,200,000 Toman` (1 vehicle)
  - **Total Optimal Cost**: **`14,200,000 Toman`**
  - **Single-Source Tehran Baseline**: **`19,200,000 Toman`**
  - **Verified Net Cost Savings**: **`5,000,000 Toman` (`26.04%`)**

## 2. Multi-Hub Fixed + Variable Cost Scenario
- **Solver Status**: `OPTIMAL` (`proven_optimal: true`, `5.98 ms`)
- **Total Cost**: `13,160,000 Toman` vs `15,180,000 Toman` single-source `THR-DC` baseline (`2,020,000 Toman` / `13.31%` savings).

## 3. Capacitated Vehicle Routing Problem (CVRP)
- Solved with Google OR-Tools Routing Solver across 5 retail delivery stops (`THR-WEST-RET`, `THR-NORTH-RET`, `KRJ-CENTER-RET`, `KRJ-EAST-RET`, `QOM-HUB-RET`) and 3 capacitated vehicles (`VEH-001`..`VEH-003`).
- Respects all vehicle carton capacities (`800/1000`, `840/1000`, `520/600`), producing explicit stop sequences, cumulative distances, transit hours, and Toman costs.

## 4. Explicit Negative & Edge-Case Handling
- **Infeasibility**: When required shortage (`9,500` cartons) exceeds total shippable network stock (`6,500` cartons), solver returns `INFEASIBLE` with explicit human-readable constraint violations instead of crashing or fabricating partial plans.
- **Invalid Inputs**: Non-positive shortages or empty source lists return `INVALID_INPUT`.
