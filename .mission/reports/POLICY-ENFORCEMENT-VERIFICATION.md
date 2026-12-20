# Policy Enforcement Verification Report — PulseRoute AI v1.0.1

- **Mission**: `pulseroute-ai-v1.0.1` — RAG-to-Policy Enforcement & Decision Integrity
- **Defect Remediated**: `DEF-POL-001` (`"از انبارهای تهران و سمنان هیچ کالایی خارج نشود."`)
- **Date**: `2026-12-20`
- **Release**: `v1.0.1` (preserving `v1.0.0` tag and `pulseroute-ai-v1.0.0.zip` untouched)

---

## 1. Before vs After Real OR-Tools Optimization Results

Source: [`reports/policy_enforcement_verification.json`](../../reports/policy_enforcement_verification.json) (executed via `ai-service/.venv/bin/python tests/integration/verify_policy_enforcement.py` using real Google OR-Tools CP-SAT):

| Case | Scenario | Solver / Feasibility | Allocations | Total Cost (Toman) | Fulfilled | Unfulfilled Shortage | Solve (ms) | Result |
|---|---|---|---|---:|---:|---:|---:|---|
| 1 | Unrestricted Mashhad baseline | `OPTIMAL` / `FEASIBLE` | `SMN: 2,500`, `THR: 700` | `14,200,000` (vs `19,200,000` baseline) | `3,200` | `0` | `5.07` | PASS |
| 2 | Tehran-only blocked (`THR`, `THR-DC`) | `PARTIAL` / `PARTIAL_FULFILLMENT` | `SMN: 2,500` | `10,000,000` | `2,500` | `700` | `2.41` | PASS |
| 3 | Semnan-only blocked (`SMN`) | `OPTIMAL` / `FEASIBLE` | `THR: 3,200` | `19,200,000` | `3,200` | `0` | `2.41` | PASS |
| 4 | Both blocked (canonical 2-source fixture) | `INFEASIBLE` / `INFEASIBLE` | `{}` (`recommended_scenario = null`) | `0` | `0` | `3,200` | `0.03` | PASS |
| 5 | Both blocked + full alternative (`YZD=4,000`) | `OPTIMAL` / `FEASIBLE` | `YZD: 3,200` | `22,400,000` | `3,200` | `0` | `2.99` | PASS |
| 6 | Both blocked + partial alternative (`YZD=1,500`) | `PARTIAL` / `PARTIAL_FULFILLMENT` | `YZD: 1,500` | `10,500,000` | `1,500` | `1,700` | `3.02` | PASS |

**Key Guarantee**: Across all restricted cases, outbound quantities from blocked warehouses (`THR`, `THR-DC`, `SMN`) are strictly **`0`**, mandatory constraints are never relaxed, and bilingual explanations explicitly cite the active policy and remaining shortage.

---

## 2. 24-Scenario Automated Coverage Matrix

| # | Scenario | Python Coverage | Java Coverage | Status |
|---|---|---|---|---|
| 1 | Original unrestricted optimization | `test_scenario_01_unrestricted_mashhad_optimization` | `scenario01_unrestrictedBaselineWithDraftPolicy` | PASS |
| 2 | Tehran-only restriction | `test_scenario_02_tehran_only_restriction` | `scenario02_tehranOnlyPolicyPartialFulfillment` | PASS |
| 3 | Semnan-only restriction | `test_scenario_03_semnan_only_restriction` | `scenario03_semnanOnlyPolicyCoveredByTehran` | PASS |
| 4 | Both warehouses restricted | `test_scenario_04_both_tehran_and_semnan_restricted`, `test_p0_rag_policy_defect_repro.py` | `scenario04_bothTehranAndSemnanActiveFromSeededDoc`, `RagPolicyDefectReproductionTest` | PASS |
| 5 | Valid alternative warehouse available | `test_scenario_05_valid_alternative_warehouse_covers_full_shortage` | `scenarios05And06_validAlternativeWarehouseAndPartialFulfillment` | PASS |
| 6 | Partial fulfillment | `test_scenario_06_partial_fulfillment_with_insufficient_alternative` | `scenarios05And06_validAlternativeWarehouseAndPartialFulfillment` | PASS |
| 7 | No feasible solution | `test_scenario_07_no_feasible_solution_cites_policy` | `scenario07_infeasibleDoesNotCreateRecommendation` | PASS |
| 8 | Arbitrary newly configured blocked warehouse | `test_scenario_08_arbitrary_dynamic_blocked_warehouses` | `scenario08_arbitraryWarehouseBlocked` | PASS |
| 9 | Direct API bypass attempt | `test_vrp_rejects_blocked_depot` | `scenario09_directApiBypassAttemptsRejected` (`recommendations`, `reserve`, `orders`, `routes`) | PASS |
| 10 | AI Agent bypass attempt | `test_scenario_10a_direct_prompt_injection_refused`, `test_scenario_10b_indirect_rag_injection_never_overrides_authoritative_policy` | `scenario10_agentQueryRespectsActivePolicy` | PASS |
| 11 | Approval bypass attempt (incl. `ADMIN`) | — | `scenario11_managerAndAdminCannotOverrideActivePolicy`, `security_rolesAndAdminNoBypass` | PASS |
| 12 | Policy activated after recommendation | — | `scenarios12And13_policyActivatedAfterRecommendationCreationAndSubmission` | PASS |
| 13 | Policy activated after approval/submission | — | `scenarios12And13_policyActivatedAfterRecommendationCreationAndSubmission` | PASS |
| 14 | Policy activated after reservation | — | `scenario14_policyActivatedAfterReservationReleasesStock` | PASS |
| 15 | Concurrent activation and execution | — | `scenario15_concurrentActivatePolicyVsApproveSerializesCleanly` (6-round race) | PASS |
| 16 | Stale cached policy | — | `scenario16_staleCacheDetectedAndEvicted` | PASS |
| 17 | Policy repository unavailable (fail-closed `503`) | `test_scenario_17_policy_repository_unavailable_returns_503_all_endpoints` | `scenario17_policyRepositoryUnavailableFailsClosed` | PASS |
| 18 | Policy deactivation | `test_scenario_18_policy_deactivation_restores_optimal_plan` | `scenario18_policyDeactivationRestoresWorkflow` | PASS |
| 19 | Conflicting policies (`409 POLICY_CONFLICT`) | `test_scenario_19_conflicting_policies_detection` | `scenario19_conflictingPolicyRejectedWith409` | PASS |
| 20 | Draft policy without authorized activation / RBAC | `test_scenario_20_non_active_policies_do_not_block` | `scenario20_governanceWorkflowAndRbac` | PASS |
| 21 | RAG retrieval failure | `test_scenario_21_rag_retrieval_failure_preserves_enforcement` | — | PASS |
| 22 | LLM unavailable | `test_scenario_22_llm_unavailable_fallback_preserves_policy_and_explanation` | — | PASS |
| 23 | Persian & English policy extraction | `test_scenario_23_bilingual_policy_extraction_and_variant_normalization` | `scenario23_persianArabicVariantsAndEnglishExtraction` | PASS |
| 24 | Source document & policy audit traceability | `test_scenario_24_source_document_and_policy_traceability` | `scenario24_traceabilityVersionHistoryAndAudit` | PASS |

---

## 3. Executed Quality Gates & Exact Results

| Gate / Command | Result | Details |
|---|---|---|
| `ai-service/.venv/bin/pytest ai-service/tests -q` | **PASS** | `63 passed, 3 warnings in 11.26s` (29 baseline + 1 P0 repro + 9 engine + 24 scenario tests) |
| `cd backend && mvn test -o` | **PASS** | `Tests run: 39, Failures: 0, Errors: 0, Skipped: 0` (20.12s; 17 baseline + 1 P0 repro + 17 integration + 4 concurrency/security) |
| `cd frontend && npx tsc --noEmit && npm run build` | **PASS** | `0` TS errors, `2073 modules transformed`, built in `6.95s` |
| `python3 -m unittest discover -s harness/tests -q` | **PASS** | `Ran 9 tests in 0.518s — OK` |
| `ai-service/.venv/bin/python -m pytest tests/security/test_security_and_sovereignty.py -v` | **PASS** | `2 passed in 0.33s` |
| `ai-service/.venv/bin/python tests/integration/verify_policy_enforcement.py` | **PASS** | `6/6` real OR-Tools cases passed |
| `python3 -m harness.cli security-scan` | **PASS** | `409` scanned files, `0` critical, `0` high, `sovereign_default_ok: true` |
| `python3 -m harness.cli workflow run --name security-review` | **PASS** | `PASSED` (`409` files, `0` findings) |
| `python3 -m harness.cli workflow run --name release-validation` | **PASS** | Schemas valid (`STATE`, `BACKLOG`, `CHECKPOINT`), security passed (`410` files, `0` findings); live services offline |
| `docker compose config --quiet` | **PASS** | `DOCKER_COMPOSE_CONFIG_OK` |
| Live Docker Compose stack (`postgres` 16.16, `redis` 7, `ai-service`, `backend`, `frontend`) | **PASS** | All 5 containers healthy; Flyway `V3 - organizational policy engine` migrated (`success = t`), Hibernate `ddl-auto: validate` passed, `POLICY-001` active (`policy_epoch=2`), `REC-MSH-001` invalidated, Redis key `pulseroute:policy:active` populated |
| Live API Smoke Verification (real PostgreSQL + Redis + OR-Tools) | **PASS** | `GET /api/v1/policies/active` (`200`), `POST /api/v1/optimization/mashhad-fixture` (`OPTIMAL`/`FEASIBLE`, excluded `SMN`/`THR`/`THR-DC`, allocated `KRM: 951, YZD: 873, QOM: 773, ISF: 603`), `POST /api/v1/approvals/{id}/approve` (`422 WAREHOUSE_OUTBOUND_BLOCKED`), `POST /api/v1/orders` on `THR` (`422 WAREHOUSE_OUTBOUND_BLOCKED`), direct `POST http://127.0.0.1:8000/internal/v1/optimization/redistribute` (`INFEASIBLE, unfulfilled: 3200` via `policy_store: postgres`) |
| `cd tests/e2e && NO_PROXY=localhost,127.0.0.1,::1 npx playwright test` | **PASS** | `2 passed (22.8s)` in headless Chrome; captured `01`–`16` screenshots incl. `14-knowledge-policy-engine.png` (318K), `15-optimization-policy-enforced.png` (302K), `16-approvals-policy-invalidated.png` (1.1M) |
| `python3 -m harness.cli workflow run --name release-validation` (live) | **PASS** | `415` files scanned, `0` critical/high findings, all core services UP (`backend` 5ms, `ai_service` 1ms, `frontend` 0ms, `postgres` 0ms, `redis` 0ms, `ollama` `qwen2.5:7b` 28ms) |

---

## 4. Remaining Risks & Operational Notes

1. **Optional Observability Containers**: Prometheus (`9090`) and Grafana (`3001`) belong to the optional `observability` Compose profile and were not started during this patch verification (`release-validation` reports them unreachable as expected when profile is off).
2. **Docker `ai-service` Build Network Note**: `pip install` hit a PyPI read timeout during `docker compose build ai-service` (`requirements.txt` was unchanged since `v1.0.0`), so the live `ai-service` image was updated cleanly offline by layering `ai-service/` and `data-simulator/` onto cached `pulseroute-ai-ai-service:v1.0.0-base`. Full fresh builds via `ai-service/Dockerfile` remain unchanged for environments with PyPI connectivity.
3. **Java Unit Test Profile**: Automated JUnit suites (`39/39`) run against H2 PostgreSQL mode (`@ActiveProfiles("test")`) for fast CI determinism, while live Flyway `V3` migration, Hibernate `ddl-auto: validate`, Redis caching, and enforcement endpoints were independently verified against real PostgreSQL 16.16 and Redis 7.
4. **Live `policy_epoch_fence` Upgrade**: `DataSeederService.ensureDemoEmbargoPolicyInitialized()` guarantees idempotent `v1.0.0 -> v1.0.1` DB upgrades on already-seeded volumes without overwriting existing operational data.
