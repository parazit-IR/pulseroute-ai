# PulseRoute AI — سامانه هوشمند تصمیم‌یار توزیع و لجستیک

**Enterprise-Grade Sovereign Distribution & Logistics Decision-Support Platform**
*(Functional Innovation MVP — Golrang Innovation Award, Challenge 9: Distribution and Logistics)*

> **Synthetic Data Notice**: PulseRoute AI operates 100% on reproducible synthetic data representing a fictional Iranian FMCG distribution network (**Parsian Pakhsh Co. — شرکت پخش پارسیان**). No confidential Golrang data, real ERP systems, or external paid commercial APIs are required or claimed.

---

## 1. Key Capabilities

- **Near-Real-Time Distribution Visibility**: 1 Central Distribution Center (`THR-DC`) + 12 regional Iranian hubs (Tehran, Karaj, Qom, Semnan, Mashhad, Isfahan, Shiraz, Tabriz, Kerman, Rasht, Ahvaz, Yazd), 100 FMCG products across 20 categories, 500 retail customers, 50 fleet vehicles, and 365+ days of seeded historical operations.
- **Genuine LightGBM Demand Forecasting**: Chronologically trained and backtested `LightGBM` pipeline (24h, 7d, 30d horizons, 90% empirical prediction intervals, stockout latent-demand adjustment, MAE/RMSE/WAPE vs Seasonal Moving-Average baseline, degradation detection, and stockout risk estimation).
- **Genuine Google OR-Tools Optimization**:
  - **CP-SAT Integer Solver**: Multi-source inventory redistribution, shortage resolution, vehicle allocation, and cost minimization in exact integer **Toman** (`MIN_COST` vs `MAX_SERVICE_LEVEL` vs single-hub baseline, explicitly distinguishing `OPTIMAL` from `FEASIBLE`, `INFEASIBLE`, and `TIMEOUT`).
  - **Routing Solver (VRP)**: Bounded regional vehicle routing with vehicle capacity and cost calculation.
  - **Verified Mashhad Shortage Fixture**: `2,500` cartons from Semnan + `700` cartons from Tehran = `14,200,000` Toman vs `19,200,000` Toman single-source baseline (**`5,000,000` Toman net savings**).
- **Sovereign On-Premise AI Agent & Bilingual RAG**:
  - Controlled 13-step operational state machine with 12 typed tools, prompt-injection defenses, deterministic numerical fact validation, and tool-call audit traces.
  - Bilingual (Persian & English) organizational knowledge retrieval over 9 synthetic SOP policy domains stored in **PostgreSQL `pgvector`** using local multilingual embeddings.
  - Supports **`DEMO`** (CPU-only deterministic `MockLlmProvider` + real LightGBM & OR-Tools), **`LOCAL-AI`** (live local **Ollama `qwen2.5:7b`**), and **`TEST`** profiles with explicit UI profile badges.
- **Strict Human-in-the-Loop (HITL) Governance**: 8-state recommendation lifecycle (`DRAFT`, `PENDING_APPROVAL`, `APPROVED`, `REJECTED`, `EXECUTING`, `EXECUTED`, `FAILED`, `CANCELLED`), role-gated manager approval (`LOGISTICS_MANAGER` / `ADMIN`), self-approval blocking, pessimistic/optimistic `InventoryReservation` oversell guards, `Idempotency-Key` deduplication, and immutable audit logs.
- **Bilingual Enterprise Dashboard**: 17 operational pages supporting seamless **Persian RTL (`fa-IR`)** and **English LTR (`en-US`)**, Toman/Rial formatting, Recharts analytics, and 100% offline **MapLibre GL JS** GeoJSON mapping.

---

## 2. Quick Start

### Standard CPU-Friendly Demo (`DEMO` Profile — No GPU or API Keys Required)
```bash
cp .env.example .env
make up
```

### Full Local Generative AI (`LOCAL-AI` Profile — Local Ollama `qwen2.5:7b`)
```bash
ollama serve &
ollama pull qwen2.5:7b
make up-local-ai
```

- **Dashboard URL**: `http://127.0.0.1:3000` (or `http://127.0.0.1:5173` in local Vite dev mode)
- **Backend OpenAPI / Swagger UI**: `http://127.0.0.1:8080/swagger-ui.html`
- **AI Service Health**: `http://127.0.0.1:8000/health`

### Local Demo Credentials
| Username | Password | Role |
|---|---|---|
| `manager` | `Manager@1234` | `LOGISTICS_MANAGER` (Approves operational transfers) |
| `admin` | `Admin@1234` | `ADMIN` (Full access + Simulation & Provider switching) |
| `operator` | `Operator@1234` | `WAREHOUSE_OPERATOR` |
| `analyst` | `Analyst@1234` | `ANALYST` |
| `auditor` | `Auditor@1234` | `AUDITOR` |

---

## 3. One-Command Operations (`Makefile`)

```bash
make setup        # Install local Python venv, Maven dependencies, and Frontend packages
make up           # Build & start containerized DEMO stack
make up-local-ai  # Build & start containerized LOCAL-AI stack (Ollama qwen2.5:7b)
make seed         # Seed reproducible synthetic dataset (seed=42) & index RAG SOPs
make demo         # Execute 14-step Mashhad Warehouse Shortage Crisis end-to-end
make train        # Train LightGBM & baseline demand forecasting models
make evaluate     # Run chronological ML backtesting & OR-Tools evaluation
make test         # Run Harness, Python pytest, Java JUnit, and React Vitest suites
make test-e2e     # Run headless Chrome Playwright E2E tests & capture screenshots
make security     # Run secret scanner, RBAC, prompt-injection & sovereignty checks
make benchmark    # Execute live API, LightGBM, OR-Tools, and RAG performance benchmarks
make status       # Inspect persistent .mission/STATE.json and service health
make resume       # Reconcile 7-step mission state and resume under agy supervisor
make down         # Stop Docker Compose stack
make release      # Validate gates and package pulseroute-ai-v1.0.0.zip + SHA-256
```

---

## 4. Documentation Index

- Architecture & Design: [ARCHITECTURE.md](ARCHITECTURE.md) | [PROVIDER_ARCHITECTURE.md](PROVIDER_ARCHITECTURE.md) | [DATA_MODEL.md](DATA_MODEL.md) | [AGENT_ARCHITECTURE.md](AGENT_ARCHITECTURE.md) | [ADRs](docs/adr/)
- Operations & Deployment: [INSTALLATION_GUIDE.md](INSTALLATION_GUIDE.md) | [ON_PREMISE_DEPLOYMENT.md](ON_PREMISE_DEPLOYMENT.md) | [API_DOCUMENTATION.md](API_DOCUMENTATION.md) | [DEVELOPMENT_GUIDE.md](DEVELOPMENT_GUIDE.md)
- User & Demo Walkthroughs: [USER_GUIDE.md](USER_GUIDE.md) | [DEMO_GUIDE.md](DEMO_GUIDE.md) | [MISSION_RECOVERY_GUIDE.md](MISSION_RECOVERY_GUIDE.md)
- Governance & Verification Reports: [MODEL_CARD.md](MODEL_CARD.md) | [LICENSE_INVENTORY.md](LICENSE_INVENTORY.md) | [FORECAST_EVALUATION_REPORT.md](FORECAST_EVALUATION_REPORT.md) | [OPTIMIZATION_EVALUATION_REPORT.md](OPTIMIZATION_EVALUATION_REPORT.md) | [LLM_EVALUATION_REPORT.md](LLM_EVALUATION_REPORT.md) | [QA_REPORT.md](QA_REPORT.md) | [SECURITY_REPORT.md](SECURITY_REPORT.md) | [PERFORMANCE_REPORT.md](PERFORMANCE_REPORT.md) | [ACCEPTANCE_CHECKLIST.md](ACCEPTANCE_CHECKLIST.md) | [RELEASE_NOTES.md](RELEASE_NOTES.md) | [KNOWN_LIMITATIONS.md](KNOWN_LIMITATIONS.md) | [PROJECT_COMPLETION_REPORT.md](PROJECT_COMPLETION_REPORT.md)
