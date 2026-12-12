# ADR-001: Modular Hexagonal Monolith Operational Core + Dedicated Python AI/OR Service

- **Status**: Accepted
- **Date**: 2026-12-12
- **Owner**: Software Architect Agent

## Context
PulseRoute AI requires enterprise transactional integrity (warehouses, inventory reservations, orders, fleet, shipments, RBAC, human-in-the-loop approvals, immutable audit logs) alongside data-science and operations-research engines (LightGBM forecasting, Google OR-Tools CP-SAT & Routing solvers, local multilingual embeddings, and controlled agentic orchestration).

## Decision
1. Build a **modular Spring Boot 3.4 (Java 21 LTS)** application (`backend/`) structured using **Clean & Hexagonal Architecture (Ports and Adapters)** as the operational core and single external REST API gateway (`/api/v1/*`) for the React dashboard.
2. Build a dedicated **Python 3.12 FastAPI** service (`ai-service/`) encapsulating LightGBM, Google OR-Tools, controlled agent state-machine workflows, and RAG ingestion/retrieval.
3. Do **not** fragment the 19 business domain modules into separate microservices; isolate them via explicit Java package boundaries, domain services, domain events, and typed port interfaces.

## Consequences
- Zero unnecessary distributed-transaction complexity across operational tables (ACID guarantees via PostgreSQL 16 + Spring `@Transactional`).
- Native access to first-class Python open-source ML/OR libraries (`lightgbm`, `ortools`, `scikit-learn`, `pandas`, `numpy`) behind typed REST/JSON contracts and Java `RestClient` adapters.
