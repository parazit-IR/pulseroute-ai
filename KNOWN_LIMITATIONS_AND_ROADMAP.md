# PulseRoute AI — Known Limitations & Production Roadmap

## 1. Honest MVP Scope Boundaries
1. **Synthetic Data Only**: All warehouses, SKUs, retail customers, orders, vehicles, and SOP policies are synthetic (`seed=42`). Connecting to live ERP/WMS/TMS systems requires implementing the corresponding Hexagonal Provider adapters (`InventoryDataProvider`, `SalesDataProvider`, `TransportDataProvider`).
2. **Offline Local Embeddings**: `LocalMultilingualEmbeddingProvider` uses a deterministic 384-dim offline cross-lingual feature embedder so zero external downloads are required. In production with pre-cached weights, an on-premise `bge-m3` or `multilingual-e5-large` adapter can be swapped via `EmbeddingProvider` without changing domain code.
3. **In-Memory Rate Limiter**: `RateLimitingFilter` is per-instance; multi-replica production deployments should swap to a Redis-backed token bucket.
4. **Pre-Built Offline Backend JAR in Docker**: `backend/Dockerfile` packages the compiled `target/pulseroute-backend-1.0.0.jar` for air-gapped offline builds; CI/CD with an internal Nexus/Artifactory mirror can use a multi-stage Maven build.

## 2. Production Roadmap (Post-MVP)
- Real-time ERP/WMS/TMS connectors (SAP/Oracle/local Iranian ERP REST/Kafka adapters).
- Automated nightly LightGBM retraining & drift-triggered alerts (`POL-ML-005`).
- Multi-echelon dynamic vehicle routing with live GPS/telematics ETA feeds.
- Enterprise SSO (Keycloak / OIDC / SAML2) integration.
