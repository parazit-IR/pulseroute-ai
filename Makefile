.PHONY: setup up up-local-ai seed demo test test-e2e train evaluate security benchmark status down resume release

SHELL := /usr/bin/env bash
NO_PROXY_LIST := localhost,127.0.0.1,::1,backend,ai-service,frontend,postgres,redis,ollama

setup:
	@echo "[PulseRoute] Preparing Python venv, Backend dependencies, and Frontend modules..."
	test -f .env || cp .env.example .env
	python3 -m venv ai-service/.venv
	ai-service/.venv/bin/pip install -r ai-service/requirements.txt
	cd backend && mvn -B dependency:go-offline test-compile
	cd frontend && npm install

up:
	@echo "[PulseRoute] Starting PulseRoute AI in standard DEMO profile (CPU-friendly, zero external paid APIs)..."
	APP_PROFILE=DEMO APP_LLM_PROVIDER=mock docker compose up -d --build
	./scripts/wait-healthy.sh

up-local-ai:
	@echo "[PulseRoute] Starting PulseRoute AI in LOCAL-AI profile (Live local Ollama + pgvector + local embeddings)..."
	APP_PROFILE=LOCAL-AI APP_LLM_PROVIDER=ollama APP_LLM_MODEL=$${APP_LLM_MODEL:-qwen2.5:7b} docker compose up -d --build
	./scripts/wait-healthy.sh

seed:
	@echo "[PulseRoute] Seeding reproducible synthetic Parsian Pakhsh FMCG dataset (seed=42)..."
	NO_PROXY=$(NO_PROXY_LIST) ./scripts/seed-demo.sh

demo:
	@echo "[PulseRoute] Executing Mashhad Warehouse Shortage Crisis end-to-end scenario..."
	NO_PROXY=$(NO_PROXY_LIST) ./scripts/run-demo-scenario.sh

test:
	@echo "[PulseRoute] Running Harness, Python AI/ML/OR/RAG, Backend Java, and Frontend unit/integration tests..."
	python3 -m unittest discover -s harness/tests -v
	NO_PROXY=$(NO_PROXY_LIST) ai-service/.venv/bin/pytest ai-service/tests tests/integration tests/security -q
	cd backend && NO_PROXY=$(NO_PROXY_LIST) mvn -B test
	cd frontend && npm run test -- --run

test-e2e:
	@echo "[PulseRoute] Executing Playwright live browser end-to-end validation..."
	cd tests/e2e && NO_PROXY=$(NO_PROXY_LIST) npx playwright test

train:
	@echo "[PulseRoute] Training LightGBM and baseline demand forecasting models..."
	PYTHONPATH=.:ai-service ai-service/.venv/bin/python -m forecasting.cli --action train

evaluate:
	@echo "[PulseRoute] Running chronological backtesting, OR-Tools evaluation, and RAG/Agent evaluation..."
	PYTHONPATH=.:ai-service ai-service/.venv/bin/python -m forecasting.cli --action evaluate

security:
	@echo "[PulseRoute] Running workspace secret scan, RBAC, prompt-injection, and sovereign policy tests..."
	python3 -m harness.cli security-scan
	NO_PROXY=$(NO_PROXY_LIST) ai-service/.venv/bin/pytest tests/security -q

benchmark:
	@echo "[PulseRoute] Running API, LightGBM forecast, and OR-Tools solver performance benchmarks..."
	NO_PROXY=$(NO_PROXY_LIST) ai-service/.venv/bin/python tests/performance/run_benchmarks.py

status:
	./scripts/mission-status.sh
	python3 -m harness.cli health

down:
	@echo "[PulseRoute] Stopping PulseRoute AI containers..."
	docker compose --profile observability down

resume:
	./scripts/resume-mission.sh

release:
	@echo "[PulseRoute] Running release validation and building pulseroute-ai-v1.0.0.zip..."
	./scripts/build-release.sh
