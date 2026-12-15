# PulseRoute AI — Quality Assurance & Test Execution Report

> **Synthetic Data Disclaimer**: All test data represents the fictional Iranian FMCG distribution network ("Parsian Pakhsh Co." — شرکت پخش پارسیان) generated deterministically (`seed=42`).

## 1. Executive Summary
All automated verification suites across the Python AI microservice, Java 21 Spring Boot operational core, React/TypeScript frontend, local engineering harness, security scanner, 14-step Mashhad crisis integration test, and live Playwright browser E2E suite passed with **zero failures**.

| Test Layer | Command | Result | Scope |
|---|---|---|---|
| Harness & Supervisor Recovery | `python3 -m unittest discover -s harness/tests -v` | **9 / 9 PASSED** | Atomic state, schema validation, `flock`, quota reset/backoff, error taxonomy, secret redaction |
| Python Synthetic Data & Providers | `ai-service/.venv/bin/pytest ai-service/tests/test_synthetic_data.py -v` | **6 / 6 PASSED** | 1 Central DC + 12 cities, 100 SKUs, 20 categories, 500 customers, 50 vehicles, >=365d sales, conservation invariant, CSV/REST providers |
| Python LightGBM & Anomaly ML | `ai-service/.venv/bin/pytest ai-service/tests/test_forecasting.py -v` | **5 / 5 PASSED** | Purged chronological split (zero leakage), 24h/7d/30d horizons, baseline comparison, stockout risk, IsolationForest + Z-score |
| Python OR-Tools Optimization | `ai-service/.venv/bin/pytest ai-service/tests/test_optimization.py -v` | **5 / 5 PASSED** | Exact Mashhad fixture (14.2M vs 19.2M Toman, 5.0M savings, OPTIMAL), multi-scenario, CVRP routing, INFEASIBLE/INVALID_INPUT |
| Python RAG & Controlled Agent | `ai-service/.venv/bin/pytest ai-service/tests/test_agent_and_rag.py -v` | **7 / 7 PASSED** | 9 bilingual SOPs, 384-dim offline embeddings, RBAC filtering, 12 typed tools, EN/FA prompt-injection refusal, fact verification, sovereign guard |
| Python FastAPI Contract | `ai-service/.venv/bin/pytest ai-service/tests/test_api_contract.py -v` | **6 / 6 PASSED** | All `/internal/v1/*` endpoints, `/health`, `/metrics`, `X-Correlation-ID`, runtime profile switching |
| Java Spring Boot Unit & Integration | `cd backend && mvn -o test` | **17 / 17 PASSED** | 8-state HITL workflow, RBAC 403, self-approval block, 409 version conflict, idempotency replay, stock calculator, JWT, sovereign outbound guard |
| Security & Sovereignty Scan | `PYTHONPATH=. ai-service/.venv/bin/pytest tests/security/test_security_and_sovereignty.py -v` | **2 / 2 PASSED** | 359 workspace files scanned, 0 critical, 0 high, `.gitignore` enforcement |
| Frontend TypeScript & Vite Build | `npm --prefix frontend run build` | **PASSED (0 errors)** | All 18 operational pages + LoginPage, Persian RTL / English LTR, MapLibre GeoJSON, Recharts |
| 14-Step Mashhad Crisis E2E API | `ai-service/.venv/bin/python tests/integration/run_mashhad_crisis_demo.py` | **14 / 14 STEPS VERIFIED** | Demand spike -> LightGBM -> Risk -> Alert -> OR-Tools -> RAG -> AI Agent -> Manager Approval -> Execution -> Inventory -> Alert Resolution -> Audit |
| Live LOCAL-AI Ollama `qwen2.5:7b` | `/api/v1/providers/switch` + `/api/v1/agent/query` | **PASSED** | Live Persian query against local Ollama `qwen2.5:7b` (`deterministicMock: false`, 3 tools, 2 citations, `factValidationPassed: true`) |
| Playwright Live Browser E2E | `npx --prefix tests/e2e playwright test --config tests/e2e/playwright.config.ts` | **1 / 1 PASSED (18.7s)** | Real headless Chrome login, RTL/LTR toggle, 13 full-page screenshots saved to `reports/screenshots/` |

## 2. Negative & Edge Cases Verified
1. Unauthorized role (`WAREHOUSE_OPERATOR`, `ANALYST`, `AUDITOR`) attempting recommendation approval -> HTTP `403` + immutable audit entry.
2. AI recommendation self-approval attempt -> blocked by `ApprovalPolicyGuard`.
3. Invalid state transition (e.g., `DRAFT -> EXECUTED`, `REJECTED -> APPROVED`) -> rejected with `InvalidStateTransitionException`.
4. Concurrent approval with stale `expectedVersion` -> HTTP `409 Conflict`.
5. Duplicate approval replay with same `Idempotency-Key` -> idempotent return without double transfer.
6. Infeasible OR-Tools shortage (shortage > total transferable stock) -> explicit `INFEASIBLE` status with constraint violation explanations.
7. Invalid optimization input (negative/zero quantities) -> explicit `INVALID_INPUT` status.
8. English & Persian prompt-injection / HITL-bypass attempts -> refused (`REFUSED_INJECTION`), zero mutations.
9. Hallucinated numerical figure in LLM output -> detected and corrected by deterministic `fact_validation`.
10. External LLM/API host call when `allowExternalNetwork=false` -> blocked by `SovereignOutboundGuard` / `SovereignNetworkGuard`.
11. Inventory conservation violation (reserved > onHand or negative transfer) -> blocked by `InventoryStockCalculator`.
12. Tampered/invalid JWT token -> rejected with HTTP `401`.
13. Invalid `.mission/` JSON schema write -> atomic rollback without corrupting persisted files.
14. Concurrent supervisor lock acquisition -> blocked cleanly via `fcntl.flock`.

## 3. Captured Live Browser Screenshots (`reports/screenshots/`)
- `01-login.png`, `02-executive-dashboard-rtl.png`, `03-executive-dashboard-ltr.png`
- `04-distribution-network-map.png`, `05-inventory-monitoring.png`, `06-lightgbm-demand-forecasting.png`
- `07-ortools-optimization-scenarios.png`, `08-ai-assistant-and-rag.png`, `09-knowledge-base-policies.png`
- `10-human-in-the-loop-approvals.png`, `11-immutable-audit-logs.png`, `12-simulation-control.png`, `13-pluggable-providers-health.png`
