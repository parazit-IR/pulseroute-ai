# Mission Handoff Context

## Active Context
- **Workspace**: `/home/jalalkamali/projects/pulseroute-ai`
- **Conversation ID**: `602f3b5a-7ac2-4958-b189-8581cf19f1cc`
- **Architecture**:
  - `backend/`: Java 21 + Spring Boot 3.4 modular hexagonal operational core (`:8080`)
  - `ai-service/`: Python 3.12 + FastAPI + LightGBM + OR-Tools + Controlled Agent State Machine + RAG (`:8000`)
  - `frontend/`: React 18 + TypeScript + Vite + Tailwind CSS + TanStack Query + Recharts + MapLibre GL JS (`:3000` / `:5173`)
  - `data-simulator/`: Deterministic seeded synthetic FMCG network generator & simulation engine
  - `infrastructure/`: PostgreSQL 16 (`pgvector`), Redis 7, Prometheus, Grafana

## Important Environment Notes
1. Host environment defines `HTTP_PROXY=http://127.0.0.1:8118` and `HTTPS_PROXY=http://127.0.0.1:8118`.
   - Always keep `NO_PROXY=localhost,127.0.0.1,::1,backend,ai-service,frontend,postgres,redis,ollama` for all internal loopback/service-to-service HTTP calls (`httpx.AsyncClient(trust_env=False)` / Java `RestClient` direct connections / `curl --noproxy '*'`).
2. Local Ollama is already running at `http://127.0.0.1:11434` with `qwen2.5:7b` installed.
3. Resume at any time via `./scripts/resume-mission.sh` or inspect via `./scripts/mission-status.sh`.
