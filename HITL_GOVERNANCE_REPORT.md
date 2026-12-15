# PulseRoute AI — Human-in-the-Loop (HITL) Governance & Audit Report

## 1. Enforced 8-State Recommendation Lifecycle
Implemented in `ApprovalPolicyGuard` and `RecommendationApprovalService`:
- `DRAFT` -> `PENDING_APPROVAL` -> `APPROVED` -> `EXECUTING` -> `EXECUTED`
- Terminal/branch states: `REJECTED`, `FAILED`, `CANCELLED`
- Illegal transitions (e.g., `DRAFT -> EXECUTED`, `REJECTED -> APPROVED`) throw `InvalidStateTransitionException` (HTTP `409`).

## 2. Separation of Duties & Concurrency Safety
- **No AI Self-Approval**: Recommendations with `createdByAi=true` cannot be approved by the creating actor or by non-manager roles (`WAREHOUSE_OPERATOR`, `ANALYST`, `AUDITOR` receive HTTP `403` + audit log).
- **Authorized Approvers**: Only `LOGISTICS_MANAGER` and `ADMIN` roles may approve or reject.
- **Optimistic Locking**: Approval/rejection requires `expectedVersion`; stale concurrent updates return HTTP `409 Conflict`.
- **Idempotency**: Optional `Idempotency-Key` header prevents duplicate execution on network retries.
- **Inventory Conservation & Reservations**: Pessimistic row locking (`InventoryItemRepository`) + `InventoryStockCalculator` ensure `transferable = onHand - reserved - safetyStock >= quantity`, creating `InventoryReservation` (`ACTIVE -> CONSUMED`), `InventoryMovement` ledger entries, and `Shipment` records atomically.

## 3. Immutable Audit Trail
Every login, recommendation creation, approval, rejection, unauthorized 403 attempt, simulation action, and provider switch writes an append-only `AuditLog` entry accessible via `GET /api/v1/audit` and the `/audit` UI page.
