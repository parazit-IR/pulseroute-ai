# Pluggable Provider Contracts Specification

PulseRoute AI enforces strict **Ports and Adapters** separation across all 15 mandatory provider boundaries.
Changing any provider is 100% configuration-driven (`APP_*_PROVIDER`) and requires zero changes to domain code.

| # | Provider Port | Config Env Key | Required Implementations | Domain Contract Guarantee |
|---|---|---|---|---|
| 1 | `LlmProvider` | `APP_LLM_PROVIDER` | `OllamaLlmProvider` (`qwen2.5:7b`), `OpenAiCompatibleLlmProvider` (internal vLLM/TGI), `MockLlmProvider` | Typed `LlmGenerationRequest`/`LlmGenerationResponse` with explicit `isDeterministicMock`, latency, token metadata, and outbound allowlist enforcement |
| 2 | `EmbeddingProvider` | `APP_EMBEDDING_PROVIDER` | `LocalMultilingualEmbeddingProvider` (local char/word n-gram + SVD/BGE-compatible multilingual Persian/English dense vectors, zero network), `DeterministicTestEmbeddingProvider` | Fixed-dimension L2-normalized float vectors (`dim=256`) |
| 3 | `VectorStoreProvider` | `APP_VECTOR_STORE_PROVIDER` | `PgVectorStoreProvider` (PostgreSQL `pgvector`), `InMemoryVectorStoreProvider` | Metadata & RBAC filtered similarity search with document version & citation refs |
| 4 | `ForecastProvider` | `APP_FORECAST_PROVIDER` | `LightGbmForecastProvider`, `SeasonalMovingAverageForecastProvider` | Chronological train/predict/evaluate contracts returning 24h, 7d, 30d demand + uncertainty bounds |
| 5 | `AnomalyDetectionProvider` | `APP_ANOMALY_PROVIDER` | `IsolationForestAnomalyProvider` (`scikit-learn`), `StatisticalZScoreAnomalyProvider` | Transport cost, delay, and demand spike anomaly scores & explanations |
| 6 | `OptimizationProvider` | `APP_OPTIMIZATION_PROVIDER` | `OrToolsOptimizationProvider` (CP-SAT + Routing), `DeterministicBaselineOptimizationProvider` | Honest `OPTIMAL` vs `FEASIBLE` vs `INFEASIBLE` vs `TIMEOUT` status, integer Toman costs, and multi-scenario plans |
| 7 | `InventoryDataProvider` | `APP_DATA_PROVIDER` | `SyntheticInventoryDataProvider`, `CsvInventoryDataProvider`, `GenericRestInventoryDataProvider` | Normalized `InventorySnapshot` & `WarehouseSafetyStock` records |
| 8 | `SalesDataProvider` | `APP_DATA_PROVIDER` | `SyntheticSalesDataProvider`, `CsvSalesDataProvider`, `GenericRestSalesDataProvider` | Normalized `SalesRecord` distinguishing `observedSalesCartons` vs `trueLatentDemandCartons` |
| 9 | `TransportDataProvider` | `APP_DATA_PROVIDER` | `SyntheticTransportDataProvider`, `CsvTransportDataProvider`, `GenericRestTransportDataProvider` | Normalized `ShipmentRecord` & `VehicleRecord` in Toman, cartons, km, hours |
| 10 | `DocumentProvider` | `APP_DOCUMENT_PROVIDER` | `LocalSyntheticMarkdownDocumentProvider`, `InMemoryDocumentProvider` | Loads synthetic Persian/English SOP documents tagged `isSynthetic=true` |
| 11 | `MapProvider` | `APP_MAP_PROVIDER` | `OfflineIranGeoJsonMapProvider` | Serves offline GeoJSON provinces, warehouse nodes, and transport corridors |
| 12 | `RoutingProvider` | `APP_ROUTING_PROVIDER` | `SyntheticIranMatrixRoutingProvider` | Deterministic road distance (`km`), transit hours, and per-carton/per-truck Toman cost matrix across 13 hubs |
| 13 | `EventPublisher` | `APP_EVENT_PROVIDER` | `InMemoryDomainEventPublisher`, `KafkaOptionalEventPublisher` | Publishes typed `DomainEvent` envelopes with `correlationId` |
| 14 | `NotificationProvider` | `APP_NOTIFICATION_PROVIDER` | `InAppAlertNotificationProvider`, `LoggingWebhookNotificationProvider` | Dispatches operational alerts and approval notifications |
| 15 | `ClockProvider` | `APP_CLOCK_PROVIDER` | `SimulatedClockProvider`, `SystemUtcClockProvider` | Provides deterministic simulation time supporting start, pause, advance, and reset |
