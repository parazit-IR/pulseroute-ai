# Active Blockers & Environmental Disclosures

- **Active Code Blockers**: None.
- **Operational Notes (`v1.0.1`)**:
  - Core live stack (`postgres` 16.16, `redis` 7, `ai-service`, `backend`, `frontend`, and local `ollama` `qwen2.5:7b`) is verified healthy.
  - Optional `observability` profile containers (`prometheus:9090`, `grafana:3001`) were not started during this verification run.
  - `ai-service` live container was built offline by layering updated code onto `pulseroute-ai-ai-service:v1.0.0-base` because PyPI timed out on unchanged `requirements.txt`.
