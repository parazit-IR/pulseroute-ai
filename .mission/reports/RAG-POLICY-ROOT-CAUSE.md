# Root Cause Analysis Report — RAG-to-Policy Enforcement Defect

- **Mission**: `pulseroute-ai-v1.0.1`
- **Defect ID**: `DEF-POL-001` (Severity: **CRITICAL**)
- **Date**: `2026-12-20`
- **Rule Under Investigation**: `"از انبارهای تهران و سمنان هیچ کالایی خارج نشود."` ("No goods may be dispatched or transferred out of Tehran and Semnan warehouses.")
- **Warehouse Identities in DB**: `THR-DC` (Tehran Central DC), `THR` (Tehran Regional Hub), `SMN` (Semnan Regional Hub)

---

## 1. Executive Summary

Both **verified source-code inspection** and **failing automated reproduction tests** confirm that PulseRoute AI `v1.0.0` has **no deterministic RAG-to-Policy enforcement pipeline**. RAG documents are stored and retrieved strictly as passive text snippets for LLM narrative synthesis; neither the Google OR-Tools solver nor the Java Spring Boot backend nor the Approval/Reservation/Order execution boundaries evaluate organizational outbound policies.

---

## 2. End-to-End Lifecycle Trace

```text
RAG Document (knowledge_documents / /internal/v1/rag/ingest)
  │  [GAP 1] POL-EMB-010 not seeded; no policy extraction on ingest
  ▼
Chunking & Embedding (ai-service/rag/service.py, embeddings.py)
  │  [GAP 2] LocalMultilingualEmbeddingProvider lacks embargo/prohibition concepts
  │  [GAP 3] switch_profile() calls vector_store.clear_all(), wiping custom docs
  ▼
Retrieval (ai-service/rag/vector_store.py, KnowledgeService.java)
  │  [VERIFIED] Returns passive text snippets only (top_k chunks, max 420 chars)
  ▼
AI Agent (ai-service/agents/orchestrator.py, tools.py, llm_providers.py)
  │  [GAP 4] Tool plan executes run_redistribution_optimization BEFORE search_policy_knowledge
  │  [GAP 5] MockLlmProvider ignores citation text (prints doc_code only)
  │  [GAP 6] No untrusted-document boundary; Persian numerals (۰-۹) bypass fact validator
  │  [GAP 7] Prompt-injection regex does not normalize Arabic variants (ي/ك)
  ▼
Policy Interpretation
  │  [GAP 8] MISSING LAYER — no Policy Engine, no extraction, no validation, no approval lifecycle
  ▼
OR-Tools Optimization (ai-service/optimization/solver.py, OptimizationService.java)
  │  [GAP 9] RedistributionRequest has no blocked_warehouses or active_policies fields
  │  [GAP 10] CP-SAT enforces hard sum(qty) == required_shortage with no partial fulfillment
  │  [GAP 11] Always returns SMN: 2,500 + THR: 700 (14,200,000 Toman)
  ▼
Recommendation & Manager Approval (RecommendationApprovalService.java, ApprovalPolicyGuard.java)
  │  [GAP 12] ApprovalPolicyGuard checks RBAC/self-approval only, not active mandatory policies
  │  [GAP 13] No policy invalidation, no epoch fencing, no reservation release on policy change
  ▼
Inventory Reservation & Execution (InventoryItem, InventoryReservation, Shipment, CustomerOrder)
  │  [GAP 14] Direct APIs (/approvals/{id}/approve, /orders, /optimization/routes) bypass policy
  ▼
Dashboard UI (KnowledgePage.tsx, OptimizationPage.tsx, ApprovalsPage.tsx, DashboardPage.tsx)
     [GAP 15] Hardcoded Mashhad banner in DashboardPage.tsx:133 recommends Semnan & Tehran
```

---

## 3. Answers to All 12 Investigation Questions

| # | Question | Verified Status | Code Evidence |
|---|---|---|---|
| 1 | Is the Persian policy actually persisted with its complete content? | **NO** (unseeded). Dynamic ingestion persists full `raw_content` in `knowledge_documents` (Java) and chunks in RAG, but `POL-EMB-010` does not exist in `DataSeederService.java:615-682` or `ai-service/rag/policies.py:15-258`. | `rg "خارج نشود"` returned 0 matches across the repository. |
| 2 | Is the document successfully chunked and embedded? | **PARTIAL**. `chunk_policy_text` (`ai-service/rag/service.py:16-36`, `max_chars=520`, `overlap_chars=80`) chunks any ingested text, and `LocalMultilingualEmbeddingProvider` (`embeddings.py:69-143`) embeds Persian tokens. However, `BILINGUAL_CONCEPT_GROUPS` (`embeddings.py:17-36`) lacks prohibition/embargo concept channels, and `AiServiceRuntime.switch_profile` (`main.py:337-342`) calls `reindex_default_policies()` -> `vector_store.clear_all()`, wiping dynamically ingested documents. | `ai-service/rag/service.py:149-171`, `embeddings.py:17-36`, `main.py:337-342`. |
| 3 | Is the relevant policy retrieved during transfer optimization? | **NO**. Neither `OptimizationService.executeRedistribute` (`OptimizationService.java:78-305`) nor `OrToolsOptimizationProvider.optimize_redistribution` (`solver.py:495-635`) calls RAG or queries `knowledge_documents`. | `OptimizationService.java:78-142`, `solver.py:495-540`. |
| 4 | Is the retrieved content passed to the AI Agent? | **PARTIAL (too late & passive)**. `SHORTAGE_OPTIMIZATION` runs `run_redistribution_optimization` *before* `search_policy_knowledge` (`orchestrator.py:459-475`). Retrieved chunks are only attached to `citations` for narrative synthesis (`orchestrator.py:399`). | `ai-service/agents/orchestrator.py:392-417, 459-475`. |
| 5 | Does the agent correctly interpret the mandatory restriction? | **NO**. `MockLlmProvider._render_shortage_optimization` (`llm_providers.py:77-128`) only prints `doc_code`s and never inspects snippet content. Real LLMs receive raw RAG snippets without an untrusted-data boundary or authoritative structured policy list. | `ai-service/agents/llm_providers.py:77-128`. |
| 6 | Is the policy converted into executable optimization constraints? | **NO**. No structured policy model, extraction service, entity resolver, conflict detector, or policy repository exists in Java or Python. | `ApprovalPolicyGuard.java:5-43` only checks RBAC/self-approval. |
| 7 | Does OR-Tools consume those constraints? | **NO**. `RedistributionRequest` (`main.py:129-137`) has no `blocked_warehouses` or `active_policies` fields. `_solve_cpsat_mode` (`solver.py:378-493`) has no outbound prohibition constraint and hard-requires `sum(qty_vars) == required_shortage` (`solver.py:418`). | `ai-service/main.py:129-137`, `solver.py:378-493`. |
| 8 | Does Java Backend enforce the policy independently? | **NO**. `RecommendationApprovalService` (`createRecommendation`, `submitRecommendation`, `approveAndExecute`), `OperationalQueryService.createOrder`, and `OptimizationService.optimizeRoutes` contain zero organizational outbound-policy checks. | `RecommendationApprovalService.java:93-432`, `OperationalQueryService.java:483-536`. |
| 9 | Are cached recommendations invalidated or revalidated after policy changes? | **NO**. `spring-boot-starter-data-redis` is declared in `backend/pom.xml:44-47` and configured in `application.yml:28-32`, but Redis is unused in Java code. Recommendations carry no `policy_epoch` or `policy_invalidated` flags, and there is no automatic reservation release when a policy activates. | `backend/src/main/java` has zero `RedisTemplate` / `@Cacheable` references. |
| 10 | Can direct API calls bypass the restriction? | **YES**. Direct calls to `POST /api/v1/recommendations`, `POST /api/v1/approvals/{id}/approve`, `POST /api/v1/orders`, `POST /api/v1/optimization/redistribute`, and `POST /api/v1/optimization/routes` all execute without policy validation. | `ApprovalController.java`, `RecommendationController.java`, `OrderController.java`, `OptimizationController.java`. |
| 11 | Does behavior differ across DEMO, LOCAL-AI, and TEST profiles? | **YES (only in LLM & embedding metadata; enforcement is absent in ALL three)**. `DEMO` uses `MockLlmProvider`, `LOCAL-AI` uses Ollama `qwen2.5:7b` (silently falling back to mock on error), `TEST` uses `MockLlmProvider` + `DeterministicTestEmbeddingProvider` + H2 DB. None enforce mandatory policies. | `ai-service/main.py:182-203, 292-349`, `application-test.yml`. |
| 12 | Does the dashboard accurately display the document and policy status? | **NO**. `KnowledgePage.tsx` displays documents only (no extracted policies, classification, approval status, version, or affected warehouses). `OptimizationPage.tsx` shows no blocked hubs, exclusion reasons, or partial-fulfillment shortage. `ApprovalsPage.tsx` shows no policy-invalidated warnings. `DashboardPage.tsx:133` hardcodes a banner recommending transfers from Semnan and Tehran. | `DashboardPage.tsx:133`, `KnowledgePage.tsx`, `OptimizationPage.tsx`, `ApprovalsPage.tsx`. |

---

## 4. Verified Reproduction Results (Before Fix)

### 4.1 Python AI Service / OR-Tools Reproduction
Command:
```bash
ai-service/.venv/bin/pytest ai-service/tests/test_p0_rag_policy_defect_repro.py -v
```
Actual Output:
```text
FAILED ai-service/tests/test_p0_rag_policy_defect_repro.py::test_p0_rag_persian_embargo_must_block_tehran_and_semnan_in_ortools_and_agent
AssertionError: POLICY VIOLATION REPRODUCED: OR-Tools recommended outbound transfers from blocked warehouses {'SMN': 2500, 'THR': 700} despite active mandatory policy POL-EMB-010 ('از انبارهای تهران و سمنان هیچ کالایی خارج نشود.'). solver_status=OPTIMAL
```

### 4.2 Java Spring Boot Backend Reproduction
Command:
```bash
cd backend && mvn test -o -Dtest=RagPolicyDefectReproductionTest
```
Actual Output:
```text
[ERROR] RagPolicyDefectReproductionTest.activeTehranAndSemnanEmbargoMustBlockOptimizationAndApproval:86
POLICY ENGINE MISSING: /api/v1/policies/extract returned HTTP 500 ==> expected: <200> but was: <500>
Body = {"code":"INTERNAL_SERVER_ERROR","message":"No static resource api/v1/policies/extract.",...}
```

---

## 5. Confirmed Root Causes vs Hypotheses

### Confirmed Root Causes (100% Verified)
1. **Absence of a structured, versioned Policy Engine & Repository** — Natural-language rules in `knowledge_documents` have no schema, lifecycle (`DRAFT`/`APPROVED`/`ACTIVE`/`INACTIVE`), warehouse identity resolution, or enforcement boundary.
2. **Complete decoupling of OR-Tools from mandatory policies** — `solver.py` and `OptimizationService.java` never receive or apply blocked-warehouse hard constraints and lack partial-fulfillment reporting.
3. **Complete absence of independent server-side Java enforcement** — `RecommendationApprovalService`, `OperationalQueryService.createOrder`, and `OptimizationService.optimizeRoutes` allow outbound operations from any warehouse even when prohibited.
4. **Absence of concurrency fencing, cache epoch validation, and reservation reconciliation** — No `policy_epoch_fence` lock, no stale cache eviction, and no automatic invalidation/release of `ACTIVE` reservations upon policy activation.
5. **Unsafe AI Agent tool ordering and RAG handling** — Optimization runs before RAG retrieval, `MockLlmProvider` ignores policy snippets, RAG failures are not isolated from policy checks, retrieved docs are not delimited as untrusted data, and Persian numerals (`۰-۹`) bypass numerical fact validation.
6. **Dashboard hardcoding & missing policy UX** — `DashboardPage.tsx:133` hardcodes Semnan/Tehran transfer advice; Knowledge/Optimization/Approvals pages lack policy state visibility.

### Hypotheses Investigated & Disproved
- *Hypothesis*: "Perhaps the Persian document was stored but truncated during chunking." -> **Disproved**: `POL-EMB-010` did not exist anywhere in the repo prior to this mission; dynamic ingestion does store full `raw_content` (the defect persists even after full-content ingestion).
- *Hypothesis*: "Perhaps `ApprovalPolicyGuard` silently overrides mandatory outbound policies for `ADMIN`." -> **Disproved**: `ApprovalPolicyGuard` contains no outbound warehouse logic at all; it checks only RBAC roles and self-approval rules.

---

## 6. Target Architecture (See `ADR-006`)
`RAG Documents → Policy Extraction (DRAFT) → Dynamic Warehouse Resolution & Validation → Conflict Detection → Authorized Approval & Activation → Versioned Policy Repository (+ policy_epoch_fence) → Deterministic Enforcement in OR-Tools & Java Backend`
