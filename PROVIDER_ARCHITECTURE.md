# Pluggable Provider Architecture (`PROVIDER_ARCHITECTURE.md`)

## 1. Design Philosophy
Every integration and computational boundary in PulseRoute AI is modeled as a **vendor-neutral Port Interface** (`com.pulseroute.domain.port.*` in Java and `ai-service/providers/ports.py` in Python).
Switching between deterministic CI test doubles, CPU-only demo engines, local sovereign LLM/embedding models, CSV/REST data feeds, or future enterprise ERP/WMS/TMS connectors requires **zero business-domain code changes**.

```mermaid
classDiagram
    class LlmProvider {
        <<interface>>
        +generate(LlmRequest) LlmResponse
        +capability() ProviderCapability
    }
    class OllamaLlmAdapter
    class OpenAiCompatibleLlmAdapter
    class MockLlmAdapter
    LlmProvider <|.. OllamaLlmAdapter
    LlmProvider <|.. OpenAiCompatibleLlmAdapter
    LlmProvider <|.. MockLlmAdapter

    class ForecastProvider {
        <<interface>>
        +predictDemand(...) List~ForecastItem~
        +trainAndEvaluate(seed) Map
    }
    class LightGbmForecastAdapter
    class SeasonalBaselineForecastAdapter
    ForecastProvider <|.. LightGbmForecastAdapter
    ForecastProvider <|.. SeasonalBaselineForecastAdapter

    class OptimizationProvider {
        <<interface>>
        +solveRedistribution(RedistributionRequest) List~ScenarioResult~
        +solveVehicleRoutes(Map) Map
    }
    class OrToolsOptimizationAdapter
    class DeterministicBaselineOptimizationAdapter
    OptimizationProvider <|.. OrToolsOptimizationAdapter
    OptimizationProvider <|.. DeterministicBaselineOptimizationAdapter
```

## 2. Complete Inventory of All 15 Pluggable Ports

1. **`LlmProvider`** (`APP_LLM_PROVIDER=mock | ollama | openai-compatible`, `APP_LLM_MODEL=qwen2.5:7b`):
   - `OllamaLlmProvider`: Connects directly (`trust_env=False`, sovereign outbound guard) to local Ollama (`http://127.0.0.1:11434`).
   - `OpenAiCompatibleLlmProvider`: Supports configurable on-premise vLLM / TGI endpoints (`APP_OPENAI_COMPAT_BASE_URL`).
   - `MockLlmProvider`: Deterministic grounded template generator explicitly flagged `deterministicMock=true` (never misrepresented as live LLM inference).
2. **`EmbeddingProvider`** (`APP_EMBEDDING_PROVIDER=local | test`):
   - `LocalMultilingualEmbeddingProvider`: Local 256-dim L2-normalized Persian/English subword + logistics semantic projection requiring zero external network calls.
   - `DeterministicTestEmbeddingProvider`: Fast hash-seeded unit-vector generator for repeatable CI tests.
3. **`VectorStoreProvider`** (`APP_VECTOR_STORE_PROVIDER=pgvector | in-memory`):
   - `PgVectorStoreProvider`: Persistent PostgreSQL 16 `pgvector` cosine similarity search (`<=>`) with RBAC role filtering.
   - `InMemoryVectorStoreProvider`: Pure in-memory cosine similarity store for fast isolated tests.
4. **`ForecastProvider`** (`APP_FORECAST_PROVIDER=lightgbm | baseline`):
   - `LightGbmForecastProvider`: Genuine `lightgbm.LGBMRegressor` with chronological splits, lag/rolling/calendar/promo features, stockout latent-demand recovery, and 90% empirical quantile intervals.
   - `SeasonalMovingAverageForecastProvider`: Day-of-week adjusted moving-average baseline.
5. **`AnomalyDetectionProvider`** (`APP_ANOMALY_PROVIDER=isolation-forest | zscore`):
   - `IsolationForestAnomalyProvider` (`scikit-learn`) and `StatisticalZScoreAnomalyProvider`.
6. **`OptimizationProvider`** (`APP_OPTIMIZATION_PROVIDER=ortools | baseline`):
   - `OrToolsOptimizationProvider`: Google OR-Tools CP-SAT integer allocation solver + Routing VRP solver.
   - `DeterministicBaselineOptimizationProvider`: Greedy cost-sorted deterministic allocator.
7. **`InventoryDataProvider`**, 8. **`SalesDataProvider`**, 9. **`TransportDataProvider`** (`APP_DATA_PROVIDER=synthetic | csv | rest`):
   - `SyntheticDataAdapter` (seeded Parsian Pakhsh FMCG generator), `CsvDataAdapter` (`POST /api/v1/inventory/import-csv`), and `GenericRestDataAdapter` (documented JSON mapping contract for future ERP/WMS/TMS endpoints, subject to `SovereignOutboundGuard`).
10. **`DocumentProvider`**: `LocalSyntheticMarkdownDocumentProvider` (`demo/policies/*.md`, all tagged `isSynthetic=true`) + `InMemoryDocumentProvider`.
11. **`MapProvider`** (`APP_MAP_PROVIDER=offline`): `OfflineIranGeoJsonMapAdapter` serving local GeoJSON hub & corridor geometry.
12. **`RoutingProvider`** (`APP_ROUTING_PROVIDER=synthetic`): `SyntheticIranMatrixRoutingAdapter` providing road distances (`km`), transit durations (`hours`), and shipping costs (`Toman`) across all 13 hubs.
13. **`EventPublisher`** (`APP_EVENT_PROVIDER=in-memory | kafka`): `InMemoryDomainEventPublisher` + optional `KafkaOptionalEventPublisher` contract.
14. **`NotificationProvider`** (`APP_NOTIFICATION_PROVIDER=in-app | webhook-log`): `InAppNotificationAdapter` + `LoggingWebhookNotificationAdapter`.
15. **`ClockProvider`** (`APP_CLOCK_PROVIDER=simulated | system`): `SimulatedClockAdapter` supporting start, pause, advance, replay, and reset + `SystemUtcClockAdapter`.

## 3. Operating Profiles

| Profile | `APP_PROFILE` | Forecasting & Optimization | LLM & RAG | Intended Use |
|---|---|---|---|---|
| **Standard Demo** | `DEMO` | Real LightGBM + Real OR-Tools | `MockLlmProvider` (`deterministicMock=true`) + Local Embeddings + `pgvector` | CPU-friendly offline showcase without GPU or external APIs |
| **Local On-Premise AI** | `LOCAL-AI` | Real LightGBM + Real OR-Tools | Live Local `Ollama` (`qwen2.5:7b`) + Local Embeddings + `pgvector` | Full sovereign on-premise generative AI + RAG inference |
| **Automated CI Test** | `TEST` | Fast CI Seed LightGBM/Baseline + OR-Tools/Baseline | Deterministic Test Adapters + In-Memory Vector Store | Fast, deterministic unit/contract/CI pipelines |
