# ADR-004: Human-in-the-Loop Approval Lifecycle and Inventory Reservations

- **Status**: Accepted
- **Date**: 2026-12-12
- **Owner**: Backend Engineering Agent & Security Engineering Agent

## Context
AI-generated operational recommendations (such as inter-warehouse stock transfers or emergency fleet dispatches) carry direct financial and service-level consequences and must never execute autonomously without authorized human approval, nor allow concurrent approvals to oversell available stock.

## Decision
1. Enforce an 8-state recommendation lifecycle:
   `DRAFT -> PENDING_APPROVAL -> APPROVED -> EXECUTING -> EXECUTED`, with terminal/branch transitions to `REJECTED`, `FAILED`, and `CANCELLED`.
2. Separate recommendation creation (`AGENT` or `ANALYST`/`OPERATOR`) from approval (`LOGISTICS_MANAGER` or `ADMIN` only). Self-approval by the AI system identity is forbidden at both service and security layers.
3. Upon approval/execution, acquire transactional database locks + `inventory_reservations` checks verifying:
   - Source warehouse `available_qty - reserved_qty - safety_stock_qty >= transfer_qty` (unless emergency override policy explicitly applies and is authorized).
   - Optimistic entity `@Version` matches the reviewed recommendation version.
   - `idempotency_key` prevents duplicate transfer execution.
4. Persist immutable `audit_logs` capturing actor, role, correlation ID, before/after state JSON, and timestamp.

## Consequences
- Concurrent approvals competing for the same Semnan or Tehran inventory deterministically serialize; overselling is impossible.
