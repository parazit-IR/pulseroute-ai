# Architecture Decision Records Index

All architectural decisions are documented in `docs/adr/` and indexed below:

| ADR | Title | Status | Summary |
|---|---|---|---|
| `ADR-001` | Modular Hexagonal Monolith + Python AI Service | Accepted | Spring Boot 3.4 (Java 21) owns operational domain, RBAC, approvals, and persistence; FastAPI (Python 3.12) owns LightGBM, OR-Tools, Agent workflow, and RAG embeddings. |
| `ADR-002` | Configuration-Driven Pluggable Provider Ports | Accepted | All external/engine capabilities (`LlmProvider`, `EmbeddingProvider`, `VectorStoreProvider`, `ForecastProvider`, `OptimizationProvider`, data, map/routing, events, clock) sit behind typed vendor-neutral ports. |
| `ADR-003` | Sovereign On-Premise Deployment & Operating Profiles | Accepted | `APP_ALLOW_EXTERNAL_NETWORK=false` by default; supports `DEMO`, `LOCAL-AI` (Ollama `qwen2.5:7b` + local embeddings + `pgvector`), and `TEST` profiles with explicit UI profile badges. |
| `ADR-004` | Human-in-the-Loop Approval & Inventory Reservations | Accepted | AI recommendations never self-execute; strict 8-state approval lifecycle with pessimistic/optimistic version check and `inventory_reservations` preventing double-spending transferable stock. |
| `ADR-005` | Atomic Mission Persistence & Official `agy` Supervisor | Accepted | `fsync` + `os.replace` schema-validated state files and `agy` v1.5.27 supervisor using `agy usage --json` and `flock` mutual exclusion. |
| `ADR-006` | Deterministic Organizational Policy Engine & Epoch-Fenced Enforcement | Accepted | Separates untrusted RAG retrieval from structured, versioned, approved policies; enforces hard constraints in OR-Tools and independent Java backend boundaries with `policy_epoch_fence` locking, fail-closed `503` semantics, and reservation release. |
