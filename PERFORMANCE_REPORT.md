# PulseRoute AI — Performance & Latency Benchmark Report

> All figures below were measured honestly against the live running stack (`backend:8080`, `ai-service:8000`, `PostgreSQL 16 pgvector`, `Redis 7`) using `tests/performance/run_benchmarks.py` and persisted in [performance_benchmarks.json](file:///home/jalalkamali/projects/pulseroute-ai/reports/performance_benchmarks.json).

## 1. Host Environment Snapshot
- **CPU Cores**: 12 (`x86_64`)
- **System Memory**: 15,733 MB total (12,125 MB used / 3,608 MB available during run)
- **Load Average (1m / 5m / 15m)**: `0.28 / 0.59 / 0.74`

## 2. Measured Live API, ML, OR-Tools & RAG Latencies

| Operation | Iterations | Errors | Throughput (req/s) | Mean (ms) | p50 (ms) | p95 (ms) | p99 (ms) | Max (ms) | Target p95 | Status |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|
| `GET /api/v1/dashboard/summary` | 25 | 0 | 74.47 | 13.43 | 13.68 | **17.42** | 21.16 | 21.16 | < 500 ms | **PASS** |
| `GET /api/v1/inventory?size=50` | 25 | 0 | 122.66 | 8.15 | 8.14 | **10.47** | 10.99 | 10.99 | < 500 ms | **PASS** |
| `GET /api/v1/forecasts?warehouseCode=MSH` | 20 | 0 | 214.71 | 4.66 | 4.65 | **5.38** | 5.47 | 5.47 | < 500 ms | **PASS** |
| `POST /api/v1/optimization/mashhad-fixture` (OR-Tools CP-SAT) | 20 | 0 | 59.85 | 16.71 | 15.61 | **27.16** | 31.39 | 31.39 | < 1500 ms | **PASS** |
| `POST /api/v1/optimization/routes` (OR-Tools VRP) | 10 | 0 | 393.18 | 2.54 | 2.58 | **2.80** | 2.80 | 2.80 | < 1500 ms | **PASS** |
| `POST /api/v1/knowledge/search` (Bilingual RAG) | 15 | 0 | 181.42 | 5.51 | 5.35 | **6.70** | 6.79 | 6.79 | < 800 ms | **PASS** |

## 3. Key Findings
- **Zero errors** across all 115 benchmark requests.
- **OR-Tools CP-SAT** solves the canonical Mashhad shortage redistribution problem to proven optimality (`OPTIMAL`) in **16.71 ms mean / 27.16 ms p95**, more than 50x faster than the 1,500 ms p95 budget.
- **Bilingual RAG retrieval** completes in **6.70 ms p95** using offline 384-dim embeddings without external network dependencies.
- **Dashboard aggregation** completes in **17.42 ms p95** across 13 warehouses, 100 products, 520 orders, and active alerts.
