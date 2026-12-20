# PulseRoute AI — Autonomous Software Engineering Mission (v1.0.1)

## 1. Mission Charter — RAG-to-Policy Enforcement & Decision Integrity
Continue development of the existing PulseRoute AI platform (`v1.0.0`, archived under `.mission/history/v1.0.0/`).
Remediate the critical business-rule enforcement defect where mandatory organizational policies stored in the RAG Knowledge Base—specifically:

> "از انبارهای تهران و سمنان هیچ کالایی خارج نشود."
> ("No goods may be dispatched or transferred out of Tehran and Semnan warehouses.")

were neither converted into structured policies nor deterministically enforced by OR-Tools, the Java Spring Boot backend, the AI Agent, or the React dashboard.

> **Core Principle**: RAG retrieval and LLM instructions alone must never be treated as sufficient enforcement of mandatory organizational policies. Authoritative policies live in a versioned Policy Repository, require authorized activation, and are enforced deterministically in OR-Tools and Java backend boundaries with transactional epoch fencing.

## 2. Preserved Architecture & Previous Release
- Previous release: `v1.0.0` (Git tag `v1.0.0`, commit `13f6314d84d3922b946fdaf58aadd136fcd8707b`, archive `pulseroute-ai-v1.0.0.zip`).
- Stack: Java 21 / Spring Boot 3.4.7 / PostgreSQL 16 (pgvector) / Redis 7, Python 3.12 / FastAPI / LightGBM / Google OR-Tools, Ollama `qwen2.5:7b` / local multilingual embeddings, React 18 / TypeScript / Tailwind / MapLibre / Recharts, AEB v1.0 harness.
- Zero hardcoded Tehran or Semnan names in production policy enforcement logic; all warehouses are resolved dynamically from the database.

## 3. Mission Phases
- **P0**: Root cause analysis, failing reproduction tests, `.mission/reports/RAG-POLICY-ROOT-CAUSE.md`, `ADR-006`.
- **P1–P2**: Flyway `V3__organizational_policy_engine.sql`, structured `OrganizationalPolicy` model, versioning, dynamic `WarehouseIdentityResolver`, Persian/English `PolicyExtractionService`, conflict detection, authorized lifecycle API (`/api/v1/policies`).
- **P3**: OR-Tools CP-SAT hard outbound constraints (`qty_i == 0`), partial fulfillment / infeasibility reporting, bilingual explanations, zero fabrication.
- **P4–P5**: Independent Java backend enforcement across recommendation creation, submission, reservation, approval/execution, orders, VRP depot routing, AI Agent, Redis/epoch-fenced policy cache, `policy_epoch_fence` concurrency lock, fail-closed `503` handling, automatic invalidation & reservation release.
- **P6**: AI Agent independent authoritative policy loading, RAG failure resilience, prompt-injection hardening, untrusted document isolation, Persian numeral fact validation.
- **P7**: React Dashboard integration in Knowledge Base, Optimization, Approvals, Dashboard, and AI Assistant (Persian RTL & English LTR).
- **P8**: All 24 mandatory regression, integration, security, concurrency, and Playwright E2E scenarios.
- **P9**: Quality gates, real PostgreSQL/Docker verification (if daemon available), documentation, Git commits, tag `v1.0.1`, and `pulseroute-ai-v1.0.1.zip` + SHA-256 checksum.
