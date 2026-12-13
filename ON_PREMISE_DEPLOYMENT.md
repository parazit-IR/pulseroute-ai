# Sovereign On-Premise Deployment Guide (`ON_PREMISE_DEPLOYMENT.md`)

## 1. Data Sovereignty Architecture
PulseRoute AI is engineered from the ground up for **100% air-gapped / sovereign on-premise enterprise operation** once container images, language packages, and local model weights are staged inside the organization's internal registry:

- **Database & Vector Index**: Local PostgreSQL 16 + `pgvector` (`pulseroute-postgres`).
- **Operational Cache**: Local Redis 7 (`pulseroute-redis`).
- **Demand Forecasting**: Local LightGBM (`lightgbm==4.5.0`) trained and persisted on local storage.
- **Mathematical Optimization**: Local Google OR-Tools (`ortools==9.11.4210`) CP-SAT & Routing solvers.
- **Embeddings**: Local multilingual 256-dim embedding engine (`LocalMultilingualEmbeddingProvider`) — zero external API calls.
- **LLM Inference**: Local Ollama (`qwen2.5:7b`) or internal OpenAI-compatible vLLM cluster (`OpenAiCompatibleLlmProvider`).
- **Maps & Typography**: Bundled local GeoJSON (`iran-outline.geojson` & `/api/v1/warehouses/map-geojson`) and system/local font stack — zero external map tile servers or Google Fonts CDNs.

## 2. Outbound Network Policy Enforcement
By default, `.env.example`, `application.yml`, and `ai-service` enforce:
```dotenv
APP_ALLOW_EXTERNAL_NETWORK=false
APP_OUTBOUND_ALLOWLIST=127.0.0.1,localhost,postgres,redis,ai-service,backend,ollama,host.docker.internal
```
Any provider configuration attempting to connect to an external internet host outside `APP_OUTBOUND_ALLOWLIST` when `APP_ALLOW_EXTERNAL_NETWORK=false` is blocked prior to socket connection by `SovereignOutboundGuard`.

## 3. Offline Staging & Verification Procedure
1. **Preparation Phase (Connected Staging Host)**:
   - Pull/build Docker images: `docker compose build` and `docker save` images for transfer to air-gapped server.
   - Stage local Ollama model archive (`~/.ollama/models`) for `qwen2.5:7b`.
2. **Runtime Phase (Isolated On-Premise Network)**:
   - Keep `APP_ALLOW_EXTERNAL_NETWORK=false`.
   - Start services via `docker compose up -d` (or `docker network create --internal` for container-level external egress isolation).
   - Verify health via `./scripts/wait-healthy.sh` and `make security`.

## 4. Production Hardening Checklist (Beyond MVP Scope)
> **Scope Notice**: PulseRoute AI v1.0.0 is an enterprise-architecture functional innovation MVP and does **not** claim formal ISO-27001 / SOC2 production certification. Before connecting real enterprise ERP/WMS feeds:
- Replace `APP_SECURITY_JWT_SECRET` and `POSTGRES_PASSWORD` via HashiCorp Vault or Kubernetes/Docker Secrets.
- Terminate TLS 1.3 at an internal reverse proxy / ingress controller with organization CA certificates.
- Integrate `Spring Security` with corporate OIDC / Active Directory / Keycloak SSO.
- Enable encrypted automated PostgreSQL WAL backups (`pg_basebackup`).
