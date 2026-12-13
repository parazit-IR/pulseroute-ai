# Demonstration Guide — Mashhad Shortage Crisis (`DEMO_GUIDE.md`)

## 1. Automated One-Command Execution
With the PulseRoute AI services running (`make up` or `make up-local-ai`), run:
```bash
make demo
```
This executes `tests/integration/run_mashhad_crisis_demo.py`, verifying all 14 required end-to-end crisis steps against live APIs and writing `reports/demo_execution_report.json`.

## 2. Canonical Optimization Fixture Verification (Section 22)
To verify the standalone mathematical optimization acceptance test:
- **Mashhad (`MSH`) Projected Shortage**: Forecast `5,000` cartons − Available `1,800` cartons − Inbound `0` = **`3,200` cartons shortage**.
- **Transferable Sources**:
  - **Semnan (`SMN`)**: `2,500` cartons @ `4,000` Toman/carton.
  - **Tehran (`THR`)**: `4,000` cartons @ `6,000` Toman/carton.
- **OR-Tools CP-SAT Proven Optimal Solution**:
  - `2,500` cartons from Semnan (`10,000,000` Toman) + `700` cartons from Tehran (`4,200,000` Toman) = **`14,200,000` Toman** (`solverStatus = OPTIMAL`, `provenOptimal = true`).
- **Single-Source Tehran Baseline**:
  - `3,200` cartons × `6,000` Toman = **`19,200,000` Toman**.
  - **Verified Net Cost Savings**: **`5,000,000` Toman (`26.04%`)**.

You can trigger this live in the UI on **Optimization & Scenario Comparison (`/optimization`) -> "Run Mashhad Fixture"** or via API (`POST /api/v1/optimization/mashhad-fixture`).

## 3. Interactive UI Walkthrough (14-Step End-to-End Crisis)
1. Log in as **`admin` / `Admin@1234`** (or **`manager` / `Manager@1234`**).
2. Open **Simulation Control (`/simulation`)** and click **Trigger Mashhad Crisis** (simulates regional promotional + seasonal demand surge in Mashhad).
3. Open **Demand Forecasting (`/forecasting`)**, filter by `MSH` (`Mashhad`), and inspect the **LightGBM** 7-day forecast, 90% confidence interval, and measured WAPE vs Seasonal Baseline.
4. Open **Inventory (`/inventory`)** (`riskOnly = true`) and **Risk & Alerts (`/alerts`)** to observe the `CRITICAL` stockout alert on `MSH`.
5. Open **Optimization (`/optimization`)** to calculate OR-Tools CP-SAT redistribution alternatives (`MIN_COST` vs `MAX_SERVICE_LEVEL` vs single-hub baseline).
6. Open **Knowledge Base (`/knowledge`)** and search in Persian (`قوانین انتقال اضطراری موجودی و حد نصاب تایید مدیر`) or English (`emergency inventory transfer approval threshold`) to retrieve cited synthetic SOP policies from `pgvector`.
7. Open **AI Assistant (`/assistant`)** and ask for a grounded shortage recommendation. Inspect the **12-tool execution trace**, **SOP citations**, **Fact Validation Passed** badge, and the newly created `PENDING_APPROVAL` recommendation (`createdByAi = true`).
8. Switch user to **`operator` / `Operator@1234`** and attempt to approve the recommendation on **Decision Approvals (`/approvals`)** — observe that RBAC blocks unauthorized approval (`403 Forbidden`) and logs the attempt in **Audit Logs (`/audit`)**!
9. Log back in as **`manager` / `Manager@1234`**, open **Decision Approvals (`/approvals`)**, review the Toman savings, and click **Approve & Execute Transfer**.
10. Verify in **Inventory (`/inventory`)**, **Transportation Monitoring (`/shipments`)**, **Risk & Alerts (`/alerts`)**, and **Audit Logs (`/audit`)** that source/destination inventories updated atomically, transfer shipments were dispatched, the Mashhad stockout alert re-evaluated, and the immutable audit record captured the financial impact.
