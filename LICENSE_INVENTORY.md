# Component & Model License Inventory (`LICENSE_INVENTORY.md`)

All runtime libraries, analytical engines, database extensions, frontend libraries, and locally supported open-weight models used by PulseRoute AI use permissive open-source licenses compatible with enterprise innovation MVP research, evaluation, and on-premise deployment.

## 1. Core Software & Engine Dependencies

| Component | Ecosystem | Version | License | Role in PulseRoute AI |
|---|---|---|---|---|
| **OpenJDK (Corretto 21)** | Java | 21.0.13 LTS | GPL-2.0-with-Classpath-Exception | JVM runtime |
| **Spring Boot / Security / Data** | Java | 3.4.7 | Apache-2.0 | Operational REST core, RBAC, JPA/Redis |
| **Flyway Community** | Java / DB | 10.20.x | Apache-2.0 | Sequential SQL schema migrations |
| **PostgreSQL** | Database | 16.x | PostgreSQL License (Permissive) | Operational relational store |
| **pgvector** | PostgreSQL / Python | 0.7+ / 0.3.6 | PostgreSQL License / MIT | Persistent vector similarity search |
| **Redis** | Cache | 7.x (7.2 Alpine) | BSD-3-Clause (Redis <= 7.2) | Operational cache |
| **FastAPI & Pydantic** | Python | 0.115.6 / 2.10.4 | MIT | Internal AI/OR service & typed contracts |
| **LightGBM** | Python ML | 4.5.0 | **MIT License** | Genuine gradient-boosted demand forecasting |
| **Google OR-Tools** | Python OR | 9.11.4210 | **Apache-2.0 License** | CP-SAT integer allocation & Routing VRP solvers |
| **scikit-learn / pandas / NumPy** | Python Data | 1.6.1 / 2.2.3 / 2.1.3 | BSD-3-Clause | Feature engineering, backtesting, IsolationForest |
| **React / React Router** | Frontend | 18.3.1 / 6.28.0 | MIT | Enterprise bilingual RTL/LTR UI |
| **TanStack Query** | Frontend | 5.62.x | MIT | Async server-state & cache synchronization |
| **Tailwind CSS & Lucide Icons** | Frontend | 3.4.17 / 0.468.0 | MIT / ISC | Accessible RTL/LTR styling & iconography |
| **Recharts** | Frontend | 2.15.x | MIT | Forecasting, cost trend, and scenario charts |
| **MapLibre GL JS** | Frontend | 4.7.1 | **BSD-3-Clause** | 100% offline GeoJSON distribution network map |
| **Prometheus & Grafana OSS** | Observability | 2.54.1 / 11.2.0 | Apache-2.0 / AGPL-3.0 (standalone OSS tool) | Metrics scraping & operational dashboards |
| **Playwright & pytest & JUnit 5** | QA / Testing | 1.49.1 / 8.3.4 / 5.11 | Apache-2.0 / MIT / EPL-2.0 | Automated unit, integration, and E2E verification |

## 2. Local AI Models & Restrictions

| Model / Engine | Active Profile | License | Commercial / On-Premise Restrictions & Notes |
|---|---|---|---|
| **Qwen2.5-7B-Instruct (`qwen2.5:7b` via Ollama)** | `LOCAL-AI` | **Apache-2.0 License** | Qwen2.5-7B is released by Alibaba Cloud under the permissive **Apache-2.0** license (unlike the 3B/72B variants, 7B has no Qwen Research-only restriction). Runs 100% locally via Ollama (MIT). Model binary weights are **never committed** to Git. |
| **Local Multilingual Subword/Lexicon Embedding Engine** | `DEMO` & `LOCAL-AI` | **MIT (In-Repo)** | Deterministic 256-dim bilingual Persian/English embedding projection running locally on CPU with zero external weight download requirement; interchangeable via `EmbeddingProvider` with `BAAI/bge-m3` (MIT License) in GPU environments. |
| **MockLlmProvider** | `DEMO` & `TEST` | **MIT (In-Repo)** | Deterministic grounded response synthesizer for CPU-only demos and repeatable CI tests; always labeled `deterministicMock=true` in API and UI. |
