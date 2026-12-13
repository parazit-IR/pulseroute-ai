# PulseRoute AI — System Architecture (`ARCHITECTURE.md`)

## 1. Architectural Vision
PulseRoute AI is an enterprise-grade, sovereign on-premise distribution and logistics decision-support platform designed for **Golrang Innovation Award — Challenge 9: Distribution and Logistics**.
It combines **Clean Architecture**, **Hexagonal Architecture (Ports and Adapters)**, **Domain-Driven Design (DDD)**, genuine **LightGBM** demand forecasting, **Google OR-Tools** mathematical optimization, **PostgreSQL `pgvector`** bilingual organizational RAG, **local LLM inference (Ollama `qwen2.5:7b`)**, and strict **Human-in-the-Loop (HITL)** operational approval governance.

> **Synthetic Data Sovereignty Notice**: All datasets, warehouses, orders, prices, and SOP policies represent the fictional Iranian FMCG distributor **Parsian Pakhsh Co. (شرکت پخش پارسیان)** and never reference or claim integration with confidential Golrang systems.

## 2. High-Level Topology

```mermaid
flowchart TD
    UI["React 18 + TypeScript + Tailwind Dashboard<br/>(Persian RTL / English LTR, MapLibre Offline GeoJSON, Recharts)"]
    API["Spring Boot 3.4 Operational Core (Java 21)<br/>REST API /api/v1/* | JWT + BCrypt RBAC | Correlation-ID"]
    DOM["19 Business Domain & Application Modules<br/>(Warehouses, Inventory & Reservations, Orders, Fleet, Shipments,<br/>8-State HITL Approvals, Audit Trail, Simulation)"]
    PORTS["15 Vendor-Independent Provider Interfaces / Ports"]
    ADAPT["Infrastructure Adapters & Sovereign Outbound Guard<br/>(APP_ALLOW_EXTERNAL_NETWORK=false)"]
    PG[("PostgreSQL 16 + pgvector<br/>Flyway V1/V2 Migrations")]
    REDIS[("Redis 7<br/>Operational Cache")]
    PY["Python 3.12 FastAPI AI & OR Engine (/internal/v1/*)"]
    ML["LightGBM Forecasting<br/>+ Seasonal Baseline + IsolationForest"]
    OR["Google OR-Tools<br/>CP-SAT Redistribution + Routing VRP"]
    AGENT["Controlled 13-Step AI Agent State Machine<br/>(12 Typed Tools + Fact & Injection Guardrails)"]
    RAG["Bilingual RAG Engine<br/>(Local Multilingual Embeddings + pgvector)"]
    OLLAMA["Local Ollama Server (:11434)<br/>qwen2.5:7b | OpenAI-Compat vLLM | MockLlmProvider"]

    UI -->|HTTPS / JSON camelCase| API
    API --> DOM
    DOM --> PORTS
    PORTS --> ADAPT
    ADAPT --> PG
    ADAPT --> REDIS
    ADAPT -->|Direct Proxy-Free HTTP / JSON snake_case| PY
    PY --> ML
    PY --> OR
    PY --> AGENT
    AGENT --> RAG
    RAG --> PG
    AGENT --> OLLAMA
```

## 3. Clean & Hexagonal Boundary Rules
1. **Pure Domain Layer (`com.pulseroute.domain.*`)**:
   - Zero imports from Ollama, OpenAI, LightGBM, OR-Tools, Kafka, Redis, or external ERP/WMS/map SDKs (enforced by automated architecture purity JUnit tests).
   - Owns invariants: inventory conservation (`opening + inbound - outbound == closing`), reservation non-negative transferable stock (`onHand - reserved - safetyStock >= 0`), and the 8-state recommendation lifecycle (`DRAFT -> PENDING_APPROVAL -> APPROVED -> EXECUTING -> EXECUTED`, plus `REJECTED`, `FAILED`, `CANCELLED`).
2. **Modular Operational Monolith + Dedicated Python AI Engine**:
   - All 19 operational domains live as explicit modular boundaries inside `backend/` sharing ACID PostgreSQL transactions, avoiding gratuitous microservice sprawl.
   - `ai-service/` isolates CPU/memory-intensive numerical libraries (`lightgbm`, `ortools`, `scikit-learn`, `pandas`, `numpy`, `pgvector`) behind versioned `/internal/v1/*` contracts.

## 4. Human-in-the-Loop Recommendation & Reservation Sequence

```mermaid
sequenceDiagram
    participant User as Distribution Manager
    participant UI as React RTL/LTR Dashboard
    participant Core as Spring Boot Core
    participant AI as Python AI / OR-Tools / RAG
    participant DB as PostgreSQL 16 (ACID)

    User->>UI: Ask AI Assistant / Trigger Shortage Analysis
    UI->>Core: POST /api/v1/agent/query
    Core->>AI: POST /internal/v1/agent/assist
    AI->>AI: 1. Forecast (LightGBM) 2. Optimize (OR-Tools CP-SAT) 3. Cite SOPs (RAG) 4. Validate Numbers
    AI-->>Core: Grounded Answer + Proposed Scenario (requires_human_approval=true)
    Core->>DB: Persist Recommendation (status=PENDING_APPROVAL, createdByAi=true)
    Core-->>UI: Trace + Citations + Pending Recommendation REC-xxx
    User->>UI: Review Costs, Policy Citations & Click Approve
    UI->>Core: POST /api/v1/approvals/{id}/approve (Idempotency-Key, expectedVersion)
    Core->>DB: Verify Role (LOGISTICS_MANAGER/ADMIN), Block Self-Approval, Lock Source InventoryItem
    Core->>DB: Create InventoryReservation, Transfer Cartons, Create Shipments & Movements
    Core->>DB: Re-evaluate Warehouse Stockout Alert & Persist ApprovalRecord + AuditLog
    Core-->>UI: Status=EXECUTED + Net Toman Savings
```
