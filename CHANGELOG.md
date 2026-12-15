# Changelog — PulseRoute AI

## [1.0.0] - 2026-12-15
### Added
- **Mission Persistence & Recovery Harness**: Atomic `.mission/` state, backlog, checkpoints (`CP-000`..`CP-007`), `agy` quota-recovery supervisor (`flock`), 19 agent specs, 20 workflows, and 9/9 unit tests.
- **Synthetic Iranian FMCG Data Engine**: Deterministic seeded generator (`seed=42`) for *Parsian Pakhsh Co.* (1 Central DC + 12 Iranian cities, 100 SKUs, 20 categories, 500 customers, 50 vehicles, >=365 days sales), CSV & REST data provider adapters.
- **LightGBM Demand Forecasting & Anomaly Detection**: Purged chronological backtesting (`WAPE 9.13%` vs `17.92%` seasonal baseline), 24h/7d/30d horizons, stockout risk scoring, IsolationForest + Z-score anomaly detection.
- **Google OR-Tools Mathematical Optimization**: CP-SAT inventory redistribution solver verified on canonical Mashhad crisis (`2,500 Semnan + 700 Tehran = 14,200,000 Toman` vs `19,200,000 Toman`, `5,000,000 Toman` / `26.04%` savings, `OPTIMAL`), multi-scenario comparison, and CVRP routing solver.
- **Bilingual Sovereign RAG & Controlled 13-Step AI Agent**: 9 synthetic Persian/English SOP policies, offline 384-dim embeddings, `pgvector` + in-memory vector stores, 12 typed tools, EN/FA prompt-injection refusal, numerical fact validation, `DEMO` / live `LOCAL-AI` (Ollama `qwen2.5:7b`) / `TEST` profiles.
- **Spring Boot 3.4 Operational Core & HITL Engine**: 18 `/api/v1/*` REST controller groups, JWT + 5-role RBAC, 8-state HITL approval workflow with optimistic locking, idempotency, reservations, and immutable audit logs.
- **Bilingual React 18 Dashboard**: All 18 operational pages + LoginPage with Persian RTL / English LTR toggle, Toman/Rial formatting, offline MapLibre Iran GeoJSON map, and Recharts visualizations.
- **Verification & Release**: 29/29 Python pytest, 17/17 Java JUnit, 9/9 harness tests, 2/2 security tests, 14/14 Mashhad crisis E2E steps, Playwright live Chrome E2E with 13 screenshots, performance benchmarks, Dockerfiles, and `pulseroute-ai-v1.0.0.zip`.
