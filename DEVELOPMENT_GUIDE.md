# Development Guide (`DEVELOPMENT_GUIDE.md`)

## 1. Monorepo Layout
```text
pulseroute-ai/
  .mission/          # Atomic schema-validated mission state, 19 agents, 20 workflows
  .github/workflows/ # CI pipeline definitions
  backend/           # Java 21 + Spring Boot 3.4 Hexagonal operational core (:8080)
  ai-service/        # Python 3.12 + FastAPI + LightGBM + OR-Tools + Agent + RAG (:8000)
  data-simulator/    # Seeded deterministic Iranian FMCG distribution simulator
  frontend/          # React 18 + TypeScript + Vite + Tailwind + MapLibre + Recharts (:3000/:5173)
  contracts/         # OpenAPI 3.1, Java<->Python JSON contracts, 15 provider specs
  infrastructure/    # Prometheus & Grafana provisioning
  harness/           # Zero-dependency local engineering harness & agy supervisor
  scripts/           # Mission runner, recovery, health wait, seed, demo, and release scripts
  tests/             # Cross-service integration, Playwright E2E, security, and performance suites
  docs/              # ADRs and categorized architecture/API/user docs
  reports/           # Measured ML, OR-Tools, LLM, QA, security, performance JSONs & screenshots
  demo/              # Synthetic bilingual organizational SOP policy Markdown corpus
```

## 2. Makefile Reference
- `make setup`: Create `.env`, install Python `.venv`, cache Maven artifacts, install `frontend` npm modules.
- `make up`: Build and start full containerized stack in `DEMO` profile.
- `make up-local-ai`: Build and start stack in `LOCAL-AI` profile (`Ollama` `qwen2.5:7b` + `pgvector`).
- `make seed`: Seed reproducible synthetic dataset (`seed=42`) and re-index SOP policies.
- `make demo`: Execute 14-step Mashhad crisis end-to-end verification.
- `make test`: Run Harness, Python (`pytest`), Backend (`mvn test`), and Frontend (`vitest`) test suites.
- `make test-e2e`: Run headless Chrome Playwright E2E tests and save screenshots to `reports/screenshots/`.
- `make train` / `make evaluate`: Train and backtest LightGBM vs Seasonal Baseline.
- `make security`: Run workspace secret scanner and security/RBAC/injection tests.
- `make benchmark`: Measure live API, LightGBM, OR-Tools, and RAG latencies.
- `make status`: Show `.mission/STATE.json` status and service health.
- `make resume`: Reconcile and resume autonomous mission supervisor.
- `make down`: Stop all Docker Compose services.
- `make release`: Validate gates and package `pulseroute-ai-v1.0.0.zip` + SHA-256 checksum.

## 3. Adding a New Pluggable Provider Adapter
1. Implement the corresponding pure domain port interface in `com.pulseroute.domain.port.*` (Java) or `ai-service/providers/ports.py` (Python).
2. Register the adapter key under `pulseroute.providers.*` (`application.yml` / `.env`).
3. Add the new adapter key to the **Provider Contract Interchangeability Test** so it is verified against the exact same behavioral contract as existing implementations without modifying any domain service class.
