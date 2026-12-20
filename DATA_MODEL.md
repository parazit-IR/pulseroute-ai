# Data Model & Database Schema (`DATA_MODEL.md`)

## 1. Storage Engine & Migrations
- **Primary RDBMS**: PostgreSQL 16 with `pgvector` extension (`vector(256)` embeddings).
- **Schema Governance**: Sequential Flyway migrations (`V1__init_operational_schema.sql`, `V2__pgvector_and_knowledge.sql`, `V3__organizational_policy_engine.sql`) validated by Hibernate (`ddl-auto: validate`).
- **Operational Cache**: Redis 7 (`:6379`).
- **Monetary & Physical Units**:
  - All monetary columns (`*_toman`) are stored as exact 64-bit integers (`BIGINT`) in **Iranian Toman** (`1 Toman = 10 Rial`). Floating-point currency math is prohibited.
  - Quantities (`*_cartons`) are exact integers (`INTEGER`) representing standard product cartons.
  - Distances (`distance_km`) are `DOUBLE PRECISION` kilometers; durations (`*_hours`) are `DOUBLE PRECISION` hours.

## 2. Entity-Relationship Diagram

```mermaid
erDiagram
    WAREHOUSES ||--o{ INVENTORY_ITEMS : holds
    WAREHOUSES ||--o{ FLEET_VEHICLES : bases
    WAREHOUSES ||--o{ RETAIL_CUSTOMERS : serves
    PRODUCT_CATEGORIES ||--o{ PRODUCTS : classifies
    PRODUCTS ||--o{ INVENTORY_ITEMS : stocked_as
    INVENTORY_ITEMS ||--o{ INVENTORY_RESERVATIONS : locks
    WAREHOUSES ||--o{ INVENTORY_MOVEMENTS : logs
    RETAIL_CUSTOMERS ||--o{ CUSTOMER_ORDERS : places
    WAREHOUSES ||--o{ SHIPMENTS : dispatches
    FLEET_VEHICLES ||--o{ SHIPMENTS : carries
    WAREHOUSES ||--o{ DEMAND_FORECASTS : predicts
    WAREHOUSES ||--o{ OPERATIONAL_ALERTS : raises
    WAREHOUSES ||--o{ OPTIMIZATION_SCENARIOS : targets
    RECOMMENDATIONS ||--o{ APPROVAL_RECORDS : audited_by
    RECOMMENDATIONS ||--o{ INVENTORY_RESERVATIONS : reserves
    KNOWLEDGE_DOCUMENTS ||--o{ KNOWLEDGE_CHUNKS : embeds

    WAREHOUSES {
        bigint id PK
        varchar code UK
        varchar city_en
        varchar city_fa
        varchar warehouse_type
        int capacity_cartons
    }
    PRODUCTS {
        bigint id PK
        varchar sku UK
        varchar category_code FK
        bigint unit_price_toman
        boolean promo_active
    }
    INVENTORY_ITEMS {
        bigint id PK
        varchar warehouse_code FK
        varchar product_sku FK
        int on_hand_cartons
        int reserved_cartons
        int inbound_cartons
        int safety_stock_cartons
        bigint version
    }
    INVENTORY_RESERVATIONS {
        bigint id PK
        varchar reservation_code UK
        bigint recommendation_id FK
        int reserved_cartons
        varchar status
    }
    RECOMMENDATIONS {
        bigint id PK
        varchar recommendation_code UK
        varchar status
        varchar destination_warehouse_code FK
        varchar product_sku FK
        int total_transfer_cartons
        bigint estimated_cost_toman
        bigint estimated_savings_toman
        boolean created_by_ai
        varchar idempotency_key UK
        bigint version
    }
    KNOWLEDGE_CHUNKS {
        bigint id PK
        varchar doc_code FK
        int chunk_index
        varchar allowed_roles
        vector_256 embedding
    }
    AUDIT_LOGS {
        bigint id PK
        varchar correlation_id
        varchar actor_username
        varchar actor_role
        varchar action
        timestamptz created_at
    }
```

## 3. Concurrency & Integrity Invariants
1. **Reservation Invariant**: `CHECK (reserved_cartons <= on_hand_cartons)` and `CHECK (on_hand_cartons >= 0)` at the PostgreSQL table constraint layer, backed by pessimistic row locking + optimistic `@Version` checks during approval execution.
2. **Idempotent Mutations**: `recommendations.idempotency_key` (`UNIQUE`) guarantees retries of manager approval requests never execute duplicate inventory transfers.
3. **Synthetic Policy Guard**: `knowledge_documents.is_synthetic` (`CHECK (is_synthetic = TRUE)`) enforces explicit synthetic tagging on all ingested RAG documents.
4. **Policy Epoch Fence (`V3`)**: Singleton `policy_epoch_fence (id = 1)` serializes policy activations/deactivations (`organizational_policies` & immutable `organizational_policy_versions`) against outbound reservations, approvals, and orders via `PESSIMISTIC_WRITE` locking, preventing TOCTOU races and invalidating stale cache entries. `recommendations` and `optimization_scenarios` persist `feasibility_status`, `applied_policies_json`, `policy_invalidated`, `policy_invalidation_reason`, and `unfulfilled_shortage_cartons`.
