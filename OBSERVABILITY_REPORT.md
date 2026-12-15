# PulseRoute AI — Observability & Telemetry Report

## 1. Metrics Exposition
Both core microservices expose live Prometheus-format metrics verified during runtime testing:
- **Spring Boot Backend (`:8080/actuator/prometheus`)**: Micrometer JVM, HTTP request latency/status, HikariCP DB pool, and custom `OperationalMetrics` counters (approvals executed, rejected, alerts acknowledged, optimization runs).
- **FastAPI AI Service (`:8000/metrics`)**: Prometheus text exposition via `prometheus_client` covering Python runtime, forecast inference, OR-Tools solves, RAG retrievals, and agent executions.

## 2. Distributed Correlation Tracing
- `CorrelationIdFilter` (Java) and FastAPI `X-Correlation-ID` middleware (Python) automatically generate or propagate `X-Correlation-ID` on every HTTP request and response.
- Every `AuditLog` and `AgentExecutionTrace` record stores its `correlationId` for end-to-end root-cause traceability.

## 3. Prometheus & Grafana Provisioning
- `infrastructure/prometheus/prometheus.yml` scrapes `backend:8080/actuator/prometheus` and `ai-service:8000/metrics`.
- `infrastructure/grafana/provisioning/` and `infrastructure/grafana/dashboards/` provide pre-configured dashboards launched via `docker compose --profile observability up -d`.
