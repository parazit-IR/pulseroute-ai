# PulseRoute AI v1.0.1 — Release Notes

**Mission**: RAG-to-Policy Enforcement & Decision Integrity (`DEF-POL-001`)  
**Release Tag**: `v1.0.1` (preserves `v1.0.0` untouched)  
**Archive**: `pulseroute-ai-v1.0.1.zip` (with `pulseroute-ai-v1.0.1.zip.sha256`)

> **Synthetic Data Disclaimer**: PulseRoute AI operates 100% on reproducible synthetic data representing a fictional Iranian FMCG distribution network ("Parsian Pakhsh Co." — شرکت پخش پارسیان).

## Critical Defect Remediated (`DEF-POL-001`)
In `v1.0.0`, the mandatory Persian policy `"از انبارهای تهران و سمنان هیچ کالایی خارج نشود."` was passive RAG text only—OR-Tools and the Java backend continued recommending and executing outbound transfers (`SMN: 2,500`, `THR: 700`).

In `v1.0.1`:
1. **Versioned Policy Engine (`ADR-006`)**: Separates untrusted RAG retrieval from structured, approved, versioned, epoch-fenced organizational policies stored in `organizational_policies` and `organizational_policy_versions` (Flyway `V3`).
2. **Deterministic OR-Tools Hard Constraints**: Blocked warehouses receive hard CP-SAT constraints (`qty == 0`, `veh == 0`, `used == 0`), never relaxed; supports honest `FEASIBLE`, `PARTIAL_FULFILLMENT`, and `INFEASIBLE` reporting.
3. **Independent Java Enforcement & Concurrency Safety**: Enforced across all outbound boundaries with `policy_epoch_fence` locking, epoch-checked Redis/in-memory cache, automatic invalidation & reservation release, fail-closed `503`, conflict detection `409`, and structured `422 WAREHOUSE_OUTBOUND_BLOCKED` errors (even `ADMIN` cannot override active mandatory policies).
4. **Hardened AI Agent & RAG**: Authoritative `get_active_policies` tool runs independently of RAG; untrusted document isolation; Persian/Arabic prompt-injection & numeral-validation fixes; custom docs preserved across profile switches.
5. **Bilingual Policy Dashboard**: Knowledge Base, Optimization, Approvals, Dashboard, and AI Assistant clearly display active policies, blocked warehouses, remaining shortages, and invalidated recommendations in Persian RTL and English LTR.

## Verification Summary
- **Python AI/OR-Tools/RAG/Agent**: `63/63` pytest passed (including P0 repro & 24 scenario tests)
- **Java Backend/Security/Concurrency**: `39/39` JUnit passed (including P0 repro, 17 integration, 4 concurrency/security)
- **Before/After OR-Tools Script**: `6/6` cases passed (`reports/policy_enforcement_verification.json`)
- **Frontend**: `tsc --noEmit` 0 errors, Vite production build succeeded
- **Harness & Security**: `9/9` harness tests, `2/2` security tests, `0` critical/high findings across `415` scanned files
- **Live Stack & PostgreSQL/Redis/OR-Tools**: Flyway `V3` migrated cleanly on PostgreSQL 16.16 (`POLICY-001` active, `policy_epoch=2`, `REC-MSH-001` invalidated), Redis `pulseroute:policy:active` cached, live OR-Tools rerouted Mashhad cleanly (`KRM: 951, YZD: 873, QOM: 773, ISF: 603`), approval & order bypass attempts rejected with HTTP `422 WAREHOUSE_OUTBOUND_BLOCKED`, and direct `ai-service` requests enforced PostgreSQL policies (`INFEASIBLE, 3200`).
- **Playwright Live E2E**: `2/2` tests passed in headless Chrome (`22.8s`) capturing screenshots `01`–`16` (including `14-knowledge-policy-engine.png`, `15-optimization-policy-enforced.png`, and `16-approvals-policy-invalidated.png`).
- **Optional Profile Note**: Prometheus/Grafana (`observability` profile) were not started during this verification run.
