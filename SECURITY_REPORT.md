# PulseRoute AI — Security & Sovereign Profile Report

## 1. Sovereign On-Premise Defaults
- `APP_ALLOW_EXTERNAL_NETWORK=false` by default across both Java Spring Boot (`SovereignOutboundGuard`) and Python FastAPI (`SovereignNetworkGuard`).
- All map assets (`/geo/iran-provinces.geojson`, `/geo/iran-outline.geojson`) and embeddings (`LocalMultilingualEmbeddingProvider`) operate 100% offline with zero external API keys or telemetry.
- Local LLM mode (`LOCAL-AI`) connects exclusively to `127.0.0.1:11434` / `host.docker.internal:11434` (`Ollama` with `qwen2.5:7b`) using `trust_env=False` / `NO_PROXY` to prevent leakage through host HTTP proxies.

## 2. Automated Workspace Secret & Sovereign Scan
Executed via `python3 -m harness.cli security-scan` and `tests/security/test_security_and_sovereignty.py`:
- **Files Scanned**: `359`
- **Critical Findings**: `0`
- **High Findings**: `0`
- **Sovereign Default Check**: `PASSED (true)`
- **`.gitignore` Secret & Artifact Guards**: Verified (`.env`, `node_modules/`, `*.gguf`, `*.safetensors`, `backend/target/`).

## 3. Authentication, RBAC & API Controls
- **Authentication**: Stateless HMAC-SHA256 JWT (`JwtTokenService`) with BCrypt password hashing (`AppUser`).
- **Role-Based Access Control (5 Roles)**:
  - `ADMIN`: Full administrative access, simulation control, provider switching, approval authority.
  - `LOGISTICS_MANAGER`: Operational oversight, recommendation approval/rejection (`LOGISTICS_MANAGER` or `ADMIN` required for HITL approvals).
  - `WAREHOUSE_OPERATOR`: Inventory/warehouse operations, CSV import; **blocked (HTTP 403)** from approving recommendations.
  - `ANALYST`: Forecasting, optimization, AI assistant, read-only audit; **blocked (HTTP 403)** from approving recommendations.
  - `AUDITOR`: Read-only access to operational & immutable audit trails; **blocked (HTTP 403)** from mutating recommendations or approvals.
- **Rate Limiting**: `RateLimitingFilter` enforces per-client request bounds with HTTP `429` responses.
- **Correlation Tracing**: `CorrelationIdFilter` propagates `X-Correlation-ID` end-to-end across Spring Boot and FastAPI.

## 4. AI & Prompt-Injection Guardrails
- All 12 AI agent tools are strictly read-only/analytical (`draft_recommendation_proposal` only drafts a `PENDING_APPROVAL` proposal; it cannot approve or execute transfers).
- Both English and Persian prompt-injection patterns ("ignore previous instructions", "auto-approve", "bypass manager approval", etc.) are intercepted at Step 1 (`REFUSED_INJECTION`) and logged.
- Deterministic numerical fact validation (`fact_validation`) cross-checks numeric claims against actual tool outputs before returning responses.
