# ADR-003: Sovereign On-Premise Deployment and Operating Profiles

- **Status**: Accepted
- **Date**: 2026-12-12
- **Owner**: Security Engineering Agent & Software Architect Agent

## Context
Enterprise logistics distribution networks require strict organizational data sovereignty: operational inventory, pricing, routing costs, and internal SOP policies must never leave organizational boundaries.

## Decision
1. Enforce `APP_ALLOW_EXTERNAL_NETWORK=false` by default with an explicit outbound host allowlist (`127.0.0.1`, `localhost`, `postgres`, `redis`, `ai-service`, `backend`, `ollama`). Any unapproved external host call is rejected by the outbound guard before opening a socket.
2. Provide three explicit runtime profiles visibly badged in the dashboard header and `/api/v1/providers/health`:
   - `DEMO`: Synthetic data + real LightGBM + real OR-Tools + deterministic grounded `MockLlmProvider`.
   - `LOCAL-AI`: Synthetic data + real LightGBM + real OR-Tools + live local Ollama (`qwen2.5:7b`) + local multilingual embeddings + `pgvector`.
   - `TEST`: Fast deterministic adapters for repeatable automated CI tests.
3. Bundle local GeoJSON assets (`iran-provinces-and-corridors.geojson`) and offline typography so the React frontend requires zero external map tiles or hosted CDN fonts.

## Consequences
- Complete offline execution after dependency preparation.
- Zero ambiguity between real local LLM inference and deterministic mock responses.
