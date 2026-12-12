# PulseRoute AI — Autonomous Software Engineering Mission (v1.0)

## 1. Mission Charter
Design, implement, test, secure, document, and deliver **PulseRoute AI**, an enterprise-grade,
AI-powered distribution and logistics decision-support platform built as a functional innovation
MVP for **Golrang Innovation Award — Challenge 9: Distribution and Logistics**.

> **Synthetic Data Disclaimer**: PulseRoute AI operates 100% on reproducible synthetic data
> representing a fictional Iranian FMCG distribution network ("Parsian Pakhsh Co." — شرکت پخش پارسیان).
> No real Golrang systems, confidential company databases, or paid commercial APIs are accessed or claimed.

## 2. Core Functional Capabilities
- Near-real-time distribution network visibility across 1 central DC + 12 regional Iranian warehouses.
- Inventory monitoring, reservations, safety stock tracking, and stockout risk prediction.
- Genuine **LightGBM** demand forecasting (24h, 7d, 30d horizons) with chronological backtesting against seasonal moving-average baselines.
- Genuine **Google OR-Tools** mathematical optimization (CP-SAT integer inventory redistribution, shortage resolution, vehicle allocation, Routing solver VRP demonstration, deterministic cost & scenario comparison in Toman/Rial).
- Controlled, tool-driven AI operational decision-support state machine supporting `DEMO`, `LOCAL-AI` (local Ollama `qwen2.5:7b` + local multilingual embeddings), and `TEST` profiles.
- Organizational knowledge retrieval (RAG) over synthetic Persian & English SOP policies stored in PostgreSQL `pgvector`.
- Strict Human-in-the-Loop (HITL) manager approval state machine (`DRAFT -> PENDING_APPROVAL -> APPROVED -> EXECUTING -> EXECUTED`, plus `REJECTED`, `FAILED`, `CANCELLED`) with concurrency/reservation guards and immutable audit logs.
- Bilingual **Persian RTL / English LTR** React + TypeScript + Tailwind + MapLibre GL JS (offline GeoJSON) + Recharts operations dashboard across all 17 required operational pages.

## 3. Startup 7-Step Reconciliation Protocol
On every session startup or recovery:
1. Read `.mission/MISSION.md`.
2. Read `.mission/STATE.json` and `.mission/CHECKPOINT.json`.
3. Inspect actual Git repository state (`branch`, `HEAD`, clean/dirty working tree).
4. Reconcile mission state with actual repository state and `.mission/BACKLOG.json`.
5. Check active tasks and pending test suites.
6. Resume the next valid unfinished task whose dependencies are `DONE`.
7. Never restart completed phases unnecessarily.

## 4. Verified Host Environment Snapshot (Phase 0)
- **OS**: Linux 6.14.0-37-generic x86_64 (12 CPU cores, 16 GB RAM, 326 GB free NVMe disk)
- **Java / Maven**: OpenJDK 21.0.13 LTS (Corretto), Apache Maven 3.9.6
- **Python**: Python 3.12.3 (`venv` + `pip` 24.0)
- **Node.js**: Node v22.23.4, npm 10.9.9
- **Containers**: Docker 29.9.2, Docker Compose v5.6.1 (daemon active; `postgres:16-alpine`, `redis:7-alpine`, `nginx:alpine` cached)
- **Local LLM**: Ollama 0.40.16 active on `127.0.0.1:11434` with `qwen2.5:7b` (4.7 GB) installed
- **Browser**: `/usr/bin/google-chrome` available for headless Playwright E2E validation
- **Antigravity CLI**: `agy` v1.5.27 (`--print`, `--resume`, `--output-format json`, `agy usage --json`)
