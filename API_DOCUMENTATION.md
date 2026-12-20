# PulseRoute AI — REST & Internal API Documentation (`API_DOCUMENTATION.md`)

## 1. API Design Standards
- **OpenAPI Specification**: Full OpenAPI 3.1 schema at `contracts/openapi.yaml` and live Swagger UI at `http://127.0.0.1:8080/swagger-ui.html` (`/v3/api-docs`).
- **Versioning**: All external REST endpoints are prefixed with `/api/v1/`; internal Python AI service endpoints use `/internal/v1/`.
- **Authentication**: Stateless `Bearer <JWT>` issued by `POST /api/v1/auth/login` (BCrypt password verification).
- **Traceability**: Every request accepts or generates `X-Correlation-ID` propagated across Spring Boot, FastAPI, and `audit_logs`.
- **Idempotency**: State-mutating approval endpoints accept `Idempotency-Key` header + `expectedVersion` optimistic concurrency check.
- **Units**: Monetary fields end with `Toman` (`BIGINT`, `1 Toman = 10 Rial`); quantities end with `Cartons` (`INTEGER`); distances use `Km`; durations use `Hours`.

## 2. External REST Endpoint Groups (`http://127.0.0.1:8080`)

| Group | Base Path | Methods | Key Operations |
|---|---|---|---|
| Authentication | `/api/v1/auth` | `POST /login`, `GET /me` | Issue JWT & inspect current user + RBAC role |
| Executive Dashboard | `/api/v1/dashboard` | `GET /summary` | KPIs, operating profile badge, inventory vs demand, cost trends, risk ranking, timeline |
| Warehouses | `/api/v1/warehouses` | `GET /`, `GET /{code}`, `GET /map-geojson` | Central DC + 12 Iranian hubs & offline GeoJSON network |
| Products | `/api/v1/products` | `GET /` | Paginated 100 FMCG products across 20 categories |
| Inventory | `/api/v1/inventory` | `GET /`, `POST /import-csv` | Stock, reservations, safety stock, shortage risk, CSV import adapter |
| Sales & Orders | `/api/v1/orders` | `GET /`, `POST /` | Retail orders, fulfilled vs stockout shortfall, create simulated order |
| Fleet | `/api/v1/fleet` | `GET /` | 50 vehicles, capacities, cold-chain capability, utilization |
| Shipments | `/api/v1/shipments` | `GET /` | Inter-warehouse transfers, customer shipments, delay & cost anomaly flags |
| Forecasts | `/api/v1/forecasts` | `GET /`, `POST /train` | 24h / 7d / 30d LightGBM predictions, 90% intervals, MAE/RMSE/WAPE vs baseline |
| Alerts | `/api/v1/alerts` | `GET /`, `POST /{id}/acknowledge` | Stockout, transport anomaly, capacity, and degradation alerts |
| Optimization | `/api/v1/optimization` | `POST /redistribute`, `POST /mashhad-fixture`, `POST /routes` | Google OR-Tools CP-SAT redistribution, canonical Mashhad fixture, Routing VRP |
| Scenarios | `/api/v1/scenarios` | `GET /` | Persisted multi-scenario cost vs service-level comparisons |
| AI Agent | `/api/v1/agent` | `POST /query`, `GET /traces` | Controlled 13-step decision-support workflow, 12 typed tools, citations, audit traces |
| Knowledge Base | `/api/v1/knowledge` | `GET /documents`, `POST /documents`, `POST /search`, `POST /reindex` | Bilingual Persian/English synthetic SOP RAG over `pgvector` (with `extractedPolicies` summary) |
| Organizational Policies | `/api/v1/policies` | `GET /`, `GET /active`, `GET /audit`, `GET /{policyCode}`, `POST /`, `POST /extract`, `PUT /{policyCode}`, `POST /{policyCode}/approve`, `POST /{policyCode}/activate`, `POST /{policyCode}/deactivate` | Structured versioned policy lifecycle, dynamic Persian/English extraction (`DRAFT`), conflict detection (`409`), authorized activation/deactivation with epoch fencing |
| Recommendations | `/api/v1/recommendations` | `GET /`, `POST /`, `POST /{id}/submit`, `POST /{id}/reserve`, `POST /{id}/cancel` | 8-state recommendation lifecycle management with policy-enforced reservations |
| Approvals | `/api/v1/approvals` | `GET /`, `POST /{id}/approve`, `POST /{id}/reject` | Role-gated (`LOGISTICS_MANAGER`/`ADMIN`) HITL approval + atomic reservation & transfer execution |
| Audit Logs | `/api/v1/audit` | `GET /` | Immutable, paginated operational and security audit log |
| Simulation | `/api/v1/simulation` | `GET /status`, `POST /control` | Start, pause, advance simulated clock, trigger Mashhad crisis, replay, reset, reseed |
| Providers | `/api/v1/providers` | `GET /`, `POST /switch` | Inspect all 15 pluggable provider ports, health, sovereign policy, and switch profiles |

## 3. Standard Error Contract (`ApiError`)
```json
{
  "code": "CONFLICT | FORBIDDEN | VALIDATION_ERROR | NOT_FOUND | RATE_LIMITED | POLICY_CONFLICT | POLICY_REPOSITORY_UNAVAILABLE",
  "message": "Human-readable error description",
  "correlationId": "c93b1a8e-...",
  "timestamp": "2026-12-12T14:30:00Z",
  "details": ["Optional field-level constraint details"]
}
```

### Policy Violation Error (`HTTP 422 UNPROCESSABLE_ENTITY`)
```json
{
  "code": "WAREHOUSE_OUTBOUND_BLOCKED",
  "warehouseCode": "THR",
  "policyId": "POLICY-001",
  "policyVersion": 1,
  "sourceDocumentCode": "POL-EMB-010",
  "message": "Outbound movements from warehouse THR are prohibited by active organizational policy POLICY-001.",
  "messageFa": "خروج کالا از انبار THR به دلیل فعال بودن قانون سازمانی POLICY-001 ممنوع است.",
  "correlationId": "c93b1a8e-...",
  "timestamp": "2026-12-20T07:50:00Z",
  "details": ["..."]
}
```
