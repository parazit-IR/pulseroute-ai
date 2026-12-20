# ADR-006: Deterministic Organizational Policy Engine & Epoch-Fenced Enforcement

- **Status**: Accepted
- **Date**: `2026-12-20`
- **Mission**: `pulseroute-ai-v1.0.1` (RAG-to-Policy Enforcement & Decision Integrity)
- **Supersedes / Extends**: Extends `ADR-004` (Human-in-the-Loop Approval & Inventory Reservations)

## Context
In `v1.0.0`, organizational rules stored in the RAG Knowledge Base (such as `"از انبارهای تهران و سمنان هیچ کالایی خارج نشود."`) were retrieved solely as unstructured text snippets for LLM narrative synthesis. OR-Tools optimization, Java backend approval/execution/order endpoints, the AI Agent, and the dashboard did not enforce mandatory organizational policies deterministically.

## Decision
1. **Strict Separation of Responsibilities**:
   - **RAG Knowledge Base** stores and retrieves organizational knowledge (treated as untrusted reference text, never as executable instructions).
   - **Policy Extraction (`PolicyExtractionService`)** parses natural-language Persian/English rules into structured **candidate `DRAFT`** policies; it **never** auto-activates arbitrary instructions from documents.
   - **Dynamic Warehouse Identity Resolution (`WarehouseIdentityResolver`)** resolves codes, Persian/English names, and city names dynamically against the `warehouses` database table (zero hardcoded Tehran/Semnan names in production policy logic).
   - **Conflict Detection (`PolicyConflictDetector`)** rejects activating policies whose target warehouses, scopes, and effective windows conflict with existing active policies (`HTTP 409 POLICY_CONFLICT`).
   - **Authorized Lifecycle Governance (`/api/v1/policies`)** requires `ADMIN` or `LOGISTICS_MANAGER` role to approve, activate, or deactivate policies, recording immutable snapshots in `organizational_policy_versions` and `audit_logs`.
   - **Deterministic Enforcement** owns final authority in both **OR-Tools CP-SAT** (`model.Add(qty_i == 0)`, `veh_i == 0`, `used_i == 0`, never relaxed) and **Java Spring Boot** (`PolicyEnforcementService` at recommendation creation, submission, reservation, approval/execution, order creation, and VRP depot optimization). Human approval (`ADMIN` or `LOGISTICS_MANAGER`) cannot override an active mandatory restriction (`HTTP 422 WAREHOUSE_OUTBOUND_BLOCKED`).

2. **Concurrency & Cache Consistency via `policy_epoch_fence`**:
   - A singleton row `policy_epoch_fence (id = 1)` stores a monotonically increasing `policy_epoch`.
   - `activatePolicy` and `deactivatePolicy` acquire `PESSIMISTIC_WRITE` on `policy_epoch_fence`, increment `policy_epoch`, update policy status/version snapshot, evict `PolicyCacheService`, invalidate affected pending recommendations, and release any `ACTIVE` `InventoryReservation` rows atomically in the same transaction.
   - Outbound mutation boundaries (`reserveRecommendation`, `approveAndExecute`, `createOrder`) acquire `PESSIMISTIC_WRITE` on `policy_epoch_fence` and read authoritative active mandatory policies directly from PostgreSQL (bypassing Redis/in-memory cache) to eliminate TOCTOU race conditions.
   - Cached reads in `PolicyCacheService` validate `cachedEpoch == currentDbEpoch`; stale entries are evicted and reloaded automatically.

3. **Fail-Closed Guarantee**:
   - If the authoritative policy repository cannot be reached or read, mandatory-policy-sensitive operations fail closed with `HTTP 503 POLICY_REPOSITORY_UNAVAILABLE` and never fall back to unrestricted optimization or execution.

4. **Partial Fulfillment & Infeasibility Honesty**:
   - When active mandatory constraints exclude warehouses and remaining permitted inventory covers only part of required demand, OR-Tools solves the optimal partial plan (`feasibility_status = "PARTIAL_FULFILLMENT"`) and reports exact `unfulfilled_shortage_cartons`.
   - When zero permitted inventory exists, OR-Tools returns `feasibility_status = "INFEASIBLE"` with `recommended_scenario = null` and full unresolved shortage, never relaxing constraints or fabricating inventory.

5. **Controlled Demo Initialization vs Test Baseline**:
   - `POL-EMB-010` is seeded in `knowledge_documents` and `ai-service/rag/policies.py`.
   - Controlled by `pulseroute.policy.demo-embargo-active` (`true` in `DEMO`/`LOCAL-AI`, `false` in `TEST`). In `DEMO`/`LOCAL-AI`, `POLICY-001` is extracted, approved, and activated traceably as `admin` with full audit history (invalidating seeded `REC-MSH-001`). In `TEST`, `POLICY-001` starts as `DRAFT` so unrestricted baseline tests stay intact while policy tests explicitly activate/deactivate policies.

## Consequences
- Zero outbound movements or recommendations from blocked warehouses regardless of LLM availability, RAG failure, prompt injection, stale cache, or manager override.
- Deterministic total ordering between concurrent policy activations and transfer executions.
- Existing `v1.0.0` schema remains backward compatible via additive Flyway migration `V3__organizational_policy_engine.sql`.
