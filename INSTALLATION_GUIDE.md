# Installation Guide (`INSTALLATION_GUIDE.md`)

## 1. Hardware & Software Prerequisites

### Minimum Requirements (`DEMO` & `TEST` Profiles — CPU-Only)
- **CPU**: 4 cores x86_64 or ARM64
- **RAM**: 8 GB (16 GB recommended when running Docker + Maven + Vite concurrently)
- **Disk**: 10 GB free space
- **GPU**: **None required** (LightGBM, OR-Tools, local embeddings, and `DEMO` profile run 100% on CPU)

### Recommended Requirements (`LOCAL-AI` Profile with Local LLM)
- **CPU / GPU**: 8+ CPU cores (12 cores tested) with 16 GB RAM for CPU quantized inference (`qwen2.5:7b` via Ollama), or NVIDIA GPU with >= 8 GB VRAM for low-latency GPU token streaming.
- **Installed Runtimes (for non-containerized local dev)**:
  - Java 21 LTS + Apache Maven 3.9+
  - Python 3.12+ (`python3-venv`)
  - Node.js 22 LTS + npm 10+
  - Docker 24+ & Docker Compose v2+
  - Optional: Ollama (`ollama pull qwen2.5:7b`) for live `LOCAL-AI` generative inference

## 2. Quick Start (Docker Compose — One Command)

```bash
# 1. Copy default sovereign environment settings
cp .env.example .env

# 2. Launch standard CPU-friendly DEMO profile (PostgreSQL pgvector, Redis, AI Service, Spring Boot, React)
make up

# 3. Open the dashboard
# URL: http://127.0.0.1:3000
# Demo Manager Login: manager / Manager@1234
```

## 3. Local-AI Profile Startup (With Live Local Ollama `qwen2.5:7b`)

### CPU Execution
```bash
# Start Ollama on host CPU (default port 11434)
ollama serve &
ollama pull qwen2.5:7b

# Launch PulseRoute AI wired to local Ollama
make up-local-ai
```

### GPU Execution (NVIDIA Container Toolkit / Host GPU)
```bash
# Ollama automatically detects CUDA GPUs when present on the host:
nvidia-smi
OLLAMA_NUM_GPU=999 ollama serve &
APP_LLM_MODEL=qwen2.5:7b make up-local-ai
```

## 4. Local Bare-Metal Development Setup (Without Full Docker Build)
```bash
# Start only PostgreSQL (pgvector) and Redis in Docker
docker compose up -d postgres redis

# Install Python venv, Maven cache, and Frontend npm packages
make setup

# Start Python AI Service (:8000)
NO_PROXY=localhost,127.0.0.1,::1 PYTHONPATH=.:ai-service ai-service/.venv/bin/uvicorn ai-service.main:app --host 127.0.0.1 --port 8000 &

# Start Spring Boot Operational Core (:8080)
cd backend && NO_PROXY=localhost,127.0.0.1,::1 mvn spring-boot:run &

# Start React Vite Dev Server (:5173)
cd frontend && npm run dev
```

> **Proxy Note**: If your workstation sets `HTTP_PROXY` / `HTTPS_PROXY`, ensure `NO_PROXY=localhost,127.0.0.1,::1,backend,ai-service,frontend,postgres,redis,ollama` is exported (all `Makefile` targets and `scripts/*.sh` configure this automatically).
