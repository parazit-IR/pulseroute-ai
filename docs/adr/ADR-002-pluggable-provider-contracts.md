# ADR-002: Configuration-Driven Pluggable Provider Contracts

- **Status**: Accepted
- **Date**: 2026-12-12
- **Owner**: Software Architect Agent

## Context
Operational logistics platforms must switch cleanly between local inference engines, deterministic test doubles, offline map/routing engines, and future enterprise ERP/WMS/TMS integrations without touching business-domain logic.

## Decision
Define vendor-independent, strongly typed port interfaces across all 15+ required capability boundaries:
`LlmProvider`, `EmbeddingProvider`, `VectorStoreProvider`, `ForecastProvider`, `AnomalyDetectionProvider`, `OptimizationProvider`, `InventoryDataProvider`, `SalesDataProvider`, `TransportDataProvider`, `DocumentProvider`, `MapProvider`, `RoutingProvider`, `EventPublisher`, `NotificationProvider`, and `ClockProvider`.

Provider activation is controlled exclusively through `APP_*_PROVIDER` configuration variables (`application.yml` / environment variables), wired via registries and factory beans, and verified through provider contract tests that execute identical test suites across interchangeable adapters.

## Consequences
- Core domain classes contain zero imports from Ollama, OpenAI, LightGBM, OR-Tools, Kafka, Redis, or external map SDKs.
- Deterministic `TEST` and `DEMO` profiles run identically on CPU-only machines while `LOCAL-AI` switches to live local `Ollama` (`qwen2.5:7b`) + `pgvector` purely via configuration.
