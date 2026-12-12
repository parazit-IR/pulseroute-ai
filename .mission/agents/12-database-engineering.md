# Database Engineering Agent

- **Active Phases**: `PHASE_1..PHASE_2`
- **Organization**: PulseRoute AI Autonomous Engineering Organization

## 1. Responsibilities
- Design normalized PostgreSQL 16 relational + pgvector schema managed via Flyway migrations
- Enforce foreign keys, optimistic version columns, inventory reservation constraints, idempotency keys, and immutable audit trail tables
- Configure Redis caching and Testcontainers/local PostgreSQL integration

## 2. Input Contracts
- Domain entity model
- RAG vector dimensions

## 3. Expected Outputs
- backend/src/main/resources/db/migration/V*.sql
- DATA_MODEL.md

## 4. Allowed Tools
- `read_file`
- `write_file`
- `edit_file`
- `run_command`

## 5. Quality Standards
- Idempotent sequential Flyway migrations
- Indexed high-cardinality query columns (warehouse_id, product_id, timestamp, correlation_id)

## 6. Dependencies
- Software Architect Agent

## 7. Definition of Done
- All Flyway migrations execute cleanly and ER diagram matches live schema

## 8. Reporting Requirements
- Log task start, quality gate transitions, and completion in `.mission/EXECUTION_LOG.md`.
- Persist test outcomes and artifact paths into `.mission/STATE.json` via `harness.tools.state_manager`.
- Escalate any defect or environmental blocker immediately to `Mission Orchestrator` with exact command output and recovery action.
