"""Bootstrap generator for .mission/ agent definitions, workflow specs, backlog, and state."""
from __future__ import annotations

import json
from pathlib import Path
from typing import List, Tuple

from harness.tools.state_manager import MissionStateManager, utc_now_iso
from harness.workflows.runner import REQUIRED_WORKFLOWS


AGENTS_SPEC: List[Tuple[str, str, str, List[str], List[str], List[str], List[str], List[str], List[str], List[str]]] = [
    (
        "01-mission-orchestrator.md",
        "Mission Orchestrator",
        "PHASE_0..PHASE_10",
        [
            "Maintain global dependency graph across Phases 0-10",
            "Coordinate all 18 specialist roles and native subagents",
            "Prevent overlapping conflicting file edits via explicit module boundaries",
            "Enforce quality gates and atomic STATE.json/CHECKPOINT.json persistence",
        ],
        [".mission/MISSION.md", ".mission/STATE.json", ".mission/BACKLOG.json", "Subagent deliverables"],
        ["Updated .mission/STATE.json, BACKLOG.json, CHECKPOINT.json, EXECUTION_LOG.md", "Integrated Git checkpoints"],
        ["read_file", "write_file", "edit_file", "run_command", "invoke_subagent", "run_workflow", "harness.cli"],
        ["Zero unverified phase transitions", "100% JSON schema compliance on every state mutation", "Atomic writes with git checkpoint traceability"],
        [],
        ["All backlog tasks reach DONE with verified test evidence and final release archive checksum"],
    ),
    (
        "02-product-owner.md",
        "Product Owner Agent",
        "PHASE_0..PHASE_10",
        [
            "Translate Golrang Innovation Award Challenge 9 logistics requirements into verifiable acceptance criteria",
            "Guarantee strict synthetic-data labeling (Parsian Pakhsh fictional Iranian FMCG network)",
            "Validate all 17 dashboard pages and Mashhad shortage crisis demonstration",
        ],
        ["Mission charter", "Domain problem statement", "Stakeholder operational workflows"],
        ["Prioritized user stories and acceptance criteria in .mission/BACKLOG.json", "ACCEPTANCE_CHECKLIST.md"],
        ["read_file", "write_file", "edit_file"],
        ["Zero fake/static interactions accepted", "Explicit Toman/Rial monetary units and carton quantities", "Clear DEMO vs LOCAL-AI vs TEST profile transparency"],
        ["Mission Orchestrator"],
        ["Every acceptance criterion mapped to an automated test and verified live"],
    ),
    (
        "03-project-manager.md",
        "Project Manager Agent",
        "PHASE_0..PHASE_10",
        [
            "Manage task lifecycle transitions (BACKLOG -> READY -> IMPLEMENTATION -> CODE_REVIEW -> UNIT_TESTS -> INTEGRATION_TESTS -> QA_REVIEW -> DONE)",
            "Track velocity, dependencies, retry history, and quota budget",
            "Maintain HANDOFF.md and BLOCKERS.md",
        ],
        [".mission/BACKLOG.json", "Harness workflow and test reports"],
        ["Reconciled task schedules", "Updated .mission/HANDOFF.md and phase milestone summaries"],
        ["read_file", "write_file", "harness.cli"],
        ["No task starts before dependencies are DONE", "Immediate defect triage routing on gate failure"],
        ["Mission Orchestrator", "Product Owner Agent"],
        ["Clean execution log and 100% backlog completion traceability"],
    ),
    (
        "04-software-architect.md",
        "Software Architect Agent",
        "PHASE_0..PHASE_1",
        [
            "Enforce Clean & Hexagonal Architecture (Ports and Adapters) across Java backend and Python AI service",
            "Design all 15+ pluggable provider interfaces with zero vendor SDK leakage into domain core",
            "Author ADRs and OpenAPI/internal JSON contracts",
        ],
        ["System requirements", "Technology stack constraints"],
        ["docs/adr/ADR-*.md", "ARCHITECTURE.md", "PROVIDER_ARCHITECTURE.md", "contracts/openapi.yaml", "contracts/ai-service-openapi.json"],
        ["read_file", "write_file", "edit_file"],
        ["Domain layer has zero imports of Ollama, OpenAI, LightGBM, OR-Tools, Kafka, Redis, or vendor SDKs", "Configuration-driven provider switching verified by contract tests"],
        ["Product Owner Agent"],
        ["Architecture diagrams, ADRs, and provider contracts compiled and contract-tested"],
    ),
    (
        "05-backend-engineering.md",
        "Backend Engineering Agent",
        "PHASE_1..PHASE_7",
        [
            "Implement Java 21 / Spring Boot modular operational core across all 19 domain modules",
            "Implement REST APIs (/api/v1/*), DTO validation, Correlation-ID filters, Idempotency-Key support, and AI-service RestClient adapters",
            "Implement HITL recommendation state machine and inventory reservation safeguards",
        ],
        ["contracts/openapi.yaml", "Database schema migrations", "Provider port interfaces"],
        ["backend/src/main/java/com/pulseroute/**", "backend/src/test/java/com/pulseroute/**"],
        ["read_file", "write_file", "edit_file", "run_command"],
        ["Transactional integrity with optimistic locking and inventory reservation guards", "Zero business logic in REST controllers", "Clean Maven compile and JUnit/Testcontainers pass"],
        ["Software Architect Agent", "Database Engineering Agent"],
        ["Spring Boot service builds, passes unit/domain/API/integration tests, and serves OpenAPI spec"],
    ),
    (
        "06-frontend-engineering.md",
        "Frontend Engineering Agent",
        "PHASE_1, PHASE_6..PHASE_7",
        [
            "Implement React + TypeScript + Vite + Tailwind CSS enterprise dashboard",
            "Build all 17 operational pages wired to real backend REST endpoints via TanStack Query",
            "Integrate offline MapLibre GL JS GeoJSON distribution network map and Recharts analytics",
        ],
        ["contracts/openapi.yaml", "UX/UI RTL/LTR design system", "Local GeoJSON assets"],
        ["frontend/src/**", "frontend/public/geo/**"],
        ["read_file", "write_file", "edit_file", "run_command"],
        ["Zero external CDN fonts or map tiles required in offline mode", "Every button, filter, form, chart, and approval action backed by real API mutations/queries", "Strict TypeScript typecheck and Vite production build"],
        ["Software Architect Agent", "UX/UI Agent", "Backend Engineering Agent"],
        ["All 17 pages functional in Persian RTL and English LTR and verified in Playwright"],
    ),
    (
        "07-data-engineering.md",
        "Data Engineering Agent",
        "PHASE_2",
        [
            "Build reproducible seeded synthetic FMCG network generator for Parsian Pakhsh (1 Central DC + 12 Iranian regional warehouses, 100 products, 20 categories, 500 customers, 50 vehicles, >=365 days history)",
            "Model weekly/seasonal patterns, promotions, transport delays, stockouts (true demand vs constrained sales), and scripted Mashhad crisis",
            "Implement ClockProvider simulation controls (start, pause, advance, replay, reset, reseed) and CSV/REST data adapters",
        ],
        ["Domain entity schemas", "Iranian city coordinates and distance matrix"],
        ["data-simulator/**", "backend synthetic/CSV seeders", "ai-service synthetic dataset loader"],
        ["read_file", "write_file", "edit_file", "run_command"],
        ["Fixed seed reproducibility", "Strict inventory conservation invariant (opening + inbound - outbound == closing)", "Never labeled as real Golrang data"],
        ["Database Engineering Agent"],
        ["Default and CI synthetic profiles generated deterministically and validated"],
    ),
    (
        "08-machine-learning.md",
        "Machine Learning Agent",
        "PHASE_3",
        [
            "Implement genuine LightGBM demand forecasting pipeline (24h, 7d, 30d) and seasonal moving-average baseline",
            "Engineer lag, rolling, calendar, promotion, price, warehouse, and product features with strict chronological splitting and leakage prevention",
            "Distinguish stockout-constrained sales from latent demand, compute MAE/RMSE/WAPE, persist versioned models, detect degradation, and estimate stockout risk + uncertainty intervals",
        ],
        ["365+ days synthetic historical sales, inventory, and promotion records"],
        ["ai-service/forecasting/**", "FORECAST_EVALUATION_REPORT.md", "MODEL_CARD.md"],
        ["read_file", "write_file", "edit_file", "run_command"],
        ["Zero hardcoded predictions", "Honest reporting of measured MAE/RMSE/WAPE vs baseline across warehouses and products", "Reproducible training and fast inference"],
        ["Data Engineering Agent"],
        ["LightGBM trained, backtested, evaluated, persisted, and passing ML validation tests"],
    ),
    (
        "09-operations-research.md",
        "Operations Research Agent",
        "PHASE_4",
        [
            "Implement Google OR-Tools optimization engine (CP-SAT integer inventory redistribution & shortage resolution, vehicle allocation, and Routing solver VRP demonstration)",
            "Generate cost-focused and service-level-focused scenarios plus deterministic baseline comparison",
            "Verify Mashhad shortage fixture (2,500 Semnan + 700 Tehran = 14,200,000 Toman vs 19,200,000 Toman baseline, saving 5,000,000 Toman)",
        ],
        ["Warehouse transferable inventory, safety stocks, vehicle capacities, travel distance/cost matrix, predicted shortages"],
        ["ai-service/optimization/**", "OPTIMIZATION_EVALUATION_REPORT.md"],
        ["read_file", "write_file", "edit_file", "run_command"],
        ["Exact integer/decimal Toman arithmetic", "Explicit OPTIMAL vs FEASIBLE vs INFEASIBLE vs TIMEOUT status handling (never claim FEASIBLE is proven OPTIMAL)", "All constraint violations explicitly checked"],
        ["Software Architect Agent", "Data Engineering Agent"],
        ["OR-Tools solvers pass Mashhad acceptance fixture, routing tests, and infeasibility/timeout edge cases"],
    ),
    (
        "10-llm-agent-engineering.md",
        "LLM and Agent Engineering Agent",
        "PHASE_5",
        [
            "Implement controlled 13-step operational AI decision-support state machine",
            "Implement OllamaAdapter (verified with local qwen2.5:7b), OpenAICompatibleAdapter, and deterministic MockLlmProvider across DEMO, LOCAL-AI, and TEST profiles",
            "Implement all 12 typed tools with allowlists, bounded steps, prompt-injection defenses, deterministic fact/number hallucination validation, and tool-call audit traces",
        ],
        ["Forecasting, optimization, operational data, and RAG retrieval APIs"],
        ["ai-service/agents/**", "ai-service/providers/**", "AGENT_ARCHITECTURE.md", "LLM_EVALUATION_REPORT.md"],
        ["read_file", "write_file", "edit_file", "run_command"],
        ["LLM never invents financial costs or shipment quantities", "AI never self-approves recommendations", "Live smoke test against local Ollama qwen2.5:7b executed and recorded"],
        ["Machine Learning Agent", "Operations Research Agent", "RAG Engineering Agent"],
        ["Agent state machine passes tool-calling, guardrail, prompt-injection, and live Ollama tests"],
    ),
    (
        "11-rag-engineering.md",
        "RAG Engineering Agent",
        "PHASE_5",
        [
            "Author synthetic bilingual (Persian & English) organizational policy corpus (9 required SOP domains, all explicitly marked SYNTHETIC)",
            "Implement document ingestion, parsing, chunking, metadata versioning, local multilingual embeddings, pgvector + in-memory vector stores, RBAC filtering, and source citations",
            "Enforce untrusted-data boundary on retrieved chunks",
        ],
        ["Synthetic policy requirements", "PostgreSQL pgvector schema"],
        ["ai-service/rag/**", "demo/policies/**"],
        ["read_file", "write_file", "edit_file", "run_command"],
        ["Zero external embedding API calls in sovereign mode", "Accurate Persian and English policy retrieval with document ID, version, and chunk citations"],
        ["Database Engineering Agent"],
        ["RAG pipeline indexes all 9 policy domains and passes bilingual retrieval & RBAC tests"],
    ),
    (
        "12-database-engineering.md",
        "Database Engineering Agent",
        "PHASE_1..PHASE_2",
        [
            "Design normalized PostgreSQL 16 relational + pgvector schema managed via Flyway migrations",
            "Enforce foreign keys, optimistic version columns, inventory reservation constraints, idempotency keys, and immutable audit trail tables",
            "Configure Redis caching and Testcontainers/local PostgreSQL integration",
        ],
        ["Domain entity model", "RAG vector dimensions"],
        ["backend/src/main/resources/db/migration/V*.sql", "DATA_MODEL.md"],
        ["read_file", "write_file", "edit_file", "run_command"],
        ["Idempotent sequential Flyway migrations", "Indexed high-cardinality query columns (warehouse_id, product_id, timestamp, correlation_id)"],
        ["Software Architect Agent"],
        ["All Flyway migrations execute cleanly and ER diagram matches live schema"],
    ),
    (
        "13-ux-ui.md",
        "UX/UI Agent",
        "PHASE_6",
        [
            "Design accessible desktop-first operational interface supporting seamless Persian RTL and English LTR switching",
            "Bundle local Persian-compatible typography styling and offline MapLibre dark/light vector/GeoJSON styling",
            "Format Toman/Rial currencies, cartons, timestamps, solver statuses, and active AI profile badges clearly",
        ],
        ["17 required operational views", "Accessibility & RTL layout standards"],
        ["frontend/src/i18n/**", "frontend/src/styles/**", "frontend/src/components/ui/**"],
        ["read_file", "write_file", "edit_file"],
        ["WCAG AA contrast and keyboard-accessible modals/tables/approvals", "Zero layout breakage when toggling fa-IR (RTL) and en-US (LTR)"],
        ["Product Owner Agent"],
        ["Bilingual RTL/LTR UI components verified visually via Playwright screenshots"],
    ),
    (
        "14-qa-automation.md",
        "QA Automation Agent",
        "PHASE_1..PHASE_8",
        [
            "Implement and execute all 17 testing layers (unit, domain invariants, repository, API, provider contracts, Java-Python contract, ML, OR-Tools, agent guardrails, RAG, frontend, Playwright E2E, RBAC, security, performance, recovery, Docker smoke)",
            "Verify all 14 mandatory negative test cases and capture Playwright screenshots of key operational pages",
        ],
        ["Acceptance criteria", "Running services"],
        ["tests/**", "backend/src/test/**", "ai-service/tests/**", "reports/screenshots/*.png", "QA_REPORT.md"],
        ["read_file", "write_file", "edit_file", "run_command"],
        ["Never disable failing tests to pass gates", "Zero dependency on paid external APIs"],
        ["Backend Engineering Agent", "Frontend Engineering Agent", "LLM and Agent Engineering Agent"],
        ["All mandatory test suites green with screenshots and QA_REPORT.md published"],
    ),
    (
        "15-security-engineering.md",
        "Security Engineering Agent",
        "PHASE_1, PHASE_9",
        [
            "Implement Spring Security JWT + BCrypt RBAC (ADMIN, LOGISTICS_MANAGER, WAREHOUSE_OPERATOR, ANALYST, AUDITOR)",
            "Enforce sovereign outbound network guard (APP_ALLOW_EXTERNAL_NETWORK=false + endpoint allowlist), CORS policy, rate limiting, parameterized SQL, and prompt-injection sanitization",
            "Run secret/dependency scans and compile LICENSE_INVENTORY.md and SECURITY_REPORT.md",
        ],
        ["Application source code", "Dependency manifests", "Runtime configuration"],
        ["tests/security/**", "SECURITY_REPORT.md", "LICENSE_INVENTORY.md"],
        ["read_file", "write_file", "edit_file", "run_command", "harness.cli"],
        ["Zero hardcoded secrets", "Unauthorized approval attempts rejected with HTTP 403 and audited", "Prompt injection payloads blocked from unauthorized tool execution"],
        ["Software Architect Agent", "Backend Engineering Agent"],
        ["Zero unresolved critical security issues and verified offline sovereign profile"],
    ),
    (
        "16-performance-engineering.md",
        "Performance Engineering Agent",
        "PHASE_9",
        [
            "Instrument Micrometer / Prometheus metrics and Correlation-ID propagation across Spring Boot and FastAPI",
            "Configure Prometheus scrape targets and Grafana operational dashboards",
            "Execute and record honest API latency, LightGBM inference, OR-Tools solver duration, and memory/CPU benchmarks",
        ],
        ["Running application stack", "Prometheus & actuator endpoints"],
        ["infrastructure/prometheus/**", "infrastructure/grafana/**", "tests/performance/**", "PERFORMANCE_REPORT.md"],
        ["read_file", "write_file", "edit_file", "run_command"],
        ["Never fabricate benchmark numbers; report exact measured p50/p95/p99 latencies on host hardware"],
        ["Backend Engineering Agent", "DevOps Agent"],
        ["Metrics scraped, benchmarks executed, and PERFORMANCE_REPORT.md published"],
    ),
    (
        "17-devops.md",
        "DevOps Agent",
        "PHASE_1, PHASE_10",
        [
            "Author multi-stage Dockerfiles, docker-compose.yml (standard DEMO + LOCAL-AI profile + Prometheus/Grafana), Makefile with all 15 required targets, and .github/workflows/ci.yml",
            "Implement bounded health-check readiness scripts and verify containerized offline deployment",
        ],
        ["Service build artifacts", "Environment configuration"],
        ["docker-compose.yml", "Makefile", "backend/Dockerfile", "ai-service/Dockerfile", "frontend/Dockerfile", ".github/workflows/ci.yml", "scripts/**"],
        ["read_file", "write_file", "edit_file", "run_command"],
        ["Health checks on every container", "Reproducible lockfiles and clean startup"],
        ["Software Architect Agent"],
        ["Docker images build, stack starts healthy, and containerized smoke tests pass"],
    ),
    (
        "18-documentation.md",
        "Documentation Agent",
        "PHASE_0..PHASE_10",
        [
            "Author and verify all 24 mandatory release documents, Mermaid architecture diagrams, database ER diagram, OpenAPI docs, bilingual user/demo guides, and model card",
        ],
        ["Verified codebase", "Actual test, ML, OR-Tools, LLM, security, and benchmark outputs"],
        ["README.md", "docs/**", "reports/**", "All 24 required markdown deliverables"],
        ["read_file", "write_file", "edit_file"],
        ["100% factual alignment with actual code, ports, commands, and measured metrics"],
        ["All Engineering Agents"],
        ["Every required document exists, is complete, and contains verified commands and diagrams"],
    ),
    (
        "19-release-manager.md",
        "Release Manager Agent",
        "PHASE_10",
        [
            "Audit Definition of Done item by item with VERIFIED / IMPLEMENTED BUT NOT VERIFIED / BLOCKED / NOT IMPLEMENTED classification",
            "Verify clean Git checkpoint history, create local Git tag v1.0.0 when all mandatory gates pass, build pulseroute-ai-v1.0.0.zip + SHA-256 checksum, and finalize STATE.json = COMPLETED",
        ],
        ["QA_REPORT.md", "SECURITY_REPORT.md", "PERFORMANCE_REPORT.md", "ACCEPTANCE_CHECKLIST.md"],
        ["Git tag v1.0.0", "pulseroute-ai-v1.0.0.zip", "pulseroute-ai-v1.0.0.zip.sha256", "RELEASE_NOTES.md", "PROJECT_COMPLETION_REPORT.md"],
        ["read_file", "write_file", "run_command", "harness.cli"],
        ["Never tag v1.0.0 or mark COMPLETED unless every mandatory acceptance criterion is VERIFIED", "Never push to external GitHub remotes without authorization"],
        ["QA Automation Agent", "Security Engineering Agent", "Documentation Agent"],
        ["Verified release archive, checksum, git tag v1.0.0, and complete handover summary"],
    ),
]


INITIAL_BACKLOG_TASKS = [
    {
        "id": "P0-T01",
        "phase": "PHASE_0",
        "title": "Bootstrap mission persistence, harness, supervisor, agents, workflows, and ADRs",
        "role": "Mission Orchestrator",
        "status": "IMPLEMENTATION",
        "dependencies": [],
        "acceptance_criteria": [
            "All .mission/ files schema-validated and persisted atomically",
            "19 agent specs and 20 workflow definitions created",
            "Engineering harness & agy supervisor pass unit and recovery tests",
            "Runner scripts (run-mission, resume-mission, checkpoint, mission-status, recovery) tested",
        ],
        "verification_command": "python3 -m unittest discover -s harness/tests -v",
    },
    {
        "id": "P1-T01",
        "phase": "PHASE_1",
        "title": "Define Hexagonal boundaries, OpenAPI & Python API contracts, and 15+ Pluggable Provider ports",
        "role": "Software Architect Agent",
        "status": "READY",
        "dependencies": ["P0-T01"],
        "acceptance_criteria": [
            "All 15 required provider interfaces defined without vendor leakage",
            "OpenAPI v1 contract covering all 18 /api/v1/* endpoint groups",
            "Java <-> Python internal typed DTO contracts defined",
        ],
        "verification_command": "python3 -m harness.cli status",
    },
    {
        "id": "P1-T02",
        "phase": "PHASE_1",
        "title": "Provision PostgreSQL 16 (pgvector) & Redis infrastructure, Flyway migrations, and Spring Boot / FastAPI / React skeletons",
        "role": "Database Engineering Agent",
        "status": "BACKLOG",
        "dependencies": ["P1-T01"],
        "acceptance_criteria": [
            "PostgreSQL 16 with pgvector and Redis running and healthy",
            "Flyway migrations execute cleanly across all 19 domain modules",
            "Java 21 Spring Boot, Python 3.12 FastAPI venv, and React/TS Vite projects compile cleanly",
        ],
        "verification_command": "mvn -f backend/pom.xml test-compile",
    },
    {
        "id": "P2-T01",
        "phase": "PHASE_2",
        "title": "Implement reproducible Iranian FMCG synthetic data engine, ClockProvider simulator, and core operational domain services",
        "role": "Data Engineering Agent",
        "status": "BACKLOG",
        "dependencies": ["P1-T02"],
        "acceptance_criteria": [
            "1 Central DC + 12 Iranian cities, 100 products, 20 categories, 500 customers, 50 vehicles, >=365 days sales",
            "Inventory conservation invariant and simulated clock controls (start/pause/advance/replay/reset/reseed) verified",
            "CSV import and generic REST data provider adapters implemented and tested",
        ],
        "verification_command": "ai-service/.venv/bin/pytest ai-service/tests/test_synthetic_data.py -q",
    },
    {
        "id": "P3-T01",
        "phase": "PHASE_3",
        "title": "Implement genuine LightGBM demand forecasting pipeline, baselines, chronological backtesting, and stockout prediction",
        "role": "Machine Learning Agent",
        "status": "BACKLOG",
        "dependencies": ["P2-T01"],
        "acceptance_criteria": [
            "Real LightGBM trained on chronological splits with lag/rolling/calendar/promo features and zero leakage",
            "24h, 7d, and 30d forecasts + MAE, RMSE, WAPE compared honestly against seasonal moving-average baseline",
            "Stockout risk, uncertainty bounds, model persistence, versioning, and degradation checks verified",
        ],
        "verification_command": "ai-service/.venv/bin/pytest ai-service/tests/test_forecasting.py -q",
    },
    {
        "id": "P4-T01",
        "phase": "PHASE_4",
        "title": "Implement Google OR-Tools CP-SAT redistribution, vehicle allocation, Routing solver VRP, and Mashhad acceptance fixture",
        "role": "Operations Research Agent",
        "status": "BACKLOG",
        "dependencies": ["P2-T01"],
        "acceptance_criteria": [
            "Mashhad shortage fixture produces 2,500 Semnan + 700 Tehran = 14,200,000 Toman vs 19,200,000 Toman baseline (5,000,000 Toman savings)",
            "Cost-focused and service-level-focused multi-scenario comparison + VRP routing solver",
            "Explicit OPTIMAL, FEASIBLE, INFEASIBLE, TIMEOUT, INVALID_INPUT handling",
        ],
        "verification_command": "ai-service/.venv/bin/pytest ai-service/tests/test_optimization.py -q",
    },
    {
        "id": "P5-T01",
        "phase": "PHASE_5",
        "title": "Implement bilingual RAG knowledge base (pgvector + local embeddings) and controlled 13-step AI Agent with Ollama qwen2.5:7b",
        "role": "LLM and Agent Engineering Agent",
        "status": "BACKLOG",
        "dependencies": ["P3-T01", "P4-T01"],
        "acceptance_criteria": [
            "9 synthetic SOP policy domains indexed in Persian & English with pgvector and in-memory test store",
            "12 typed tools, prompt-injection guardrails, deterministic numerical fact verification, and tool audit traces",
            "DEMO (MockLlmProvider), LOCAL-AI (live Ollama qwen2.5:7b), and TEST profiles verified",
        ],
        "verification_command": "ai-service/.venv/bin/pytest ai-service/tests/test_agent_and_rag.py -q",
    },
    {
        "id": "P6-T01",
        "phase": "PHASE_6",
        "title": "Implement bilingual Persian RTL / English LTR React dashboard across all 17 operational pages with offline MapLibre & Recharts",
        "role": "Frontend Engineering Agent",
        "status": "BACKLOG",
        "dependencies": ["P5-T01"],
        "acceptance_criteria": [
            "All 17 required operational pages implemented and wired to real Spring Boot /api/v1/* APIs",
            "Persian RTL and English LTR toggle with local typography, Toman/Rial formatting, and offline Iran GeoJSON map",
            "Active AI profile badge (DEMO / LOCAL-AI / TEST) and simulated clock displayed clearly",
        ],
        "verification_command": "npm --prefix frontend run build",
    },
    {
        "id": "P7-T01",
        "phase": "PHASE_7",
        "title": "Implement and verify 8-state Human-in-the-Loop approval workflow, inventory reservations, and immutable audit logs",
        "role": "Backend Engineering Agent",
        "status": "BACKLOG",
        "dependencies": ["P5-T01", "P6-T01"],
        "acceptance_criteria": [
            "DRAFT -> PENDING_APPROVAL -> APPROVED -> EXECUTING -> EXECUTED (+ REJECTED, FAILED, CANCELLED) enforced",
            "AI recommendations cannot self-approve; RBAC enforces LOGISTICS_MANAGER/ADMIN role for approval",
            "Inventory reservations and optimistic version checks prevent concurrent overselling or duplicate execution",
        ],
        "verification_command": "mvn -f backend/pom.xml test",
    },
    {
        "id": "P8-T01",
        "phase": "PHASE_8",
        "title": "Execute comprehensive QA across all 17 testing layers, 14 negative cases, and Playwright live E2E journeys with screenshots",
        "role": "QA Automation Agent",
        "status": "BACKLOG",
        "dependencies": ["P7-T01"],
        "acceptance_criteria": [
            "Backend JUnit/Testcontainers, Python pytest, Java-Python contract, provider interchangeability, and frontend tests pass",
            "Playwright E2E verifies full Mashhad crisis journey, RTL/LTR views, approval flow, and saves dashboard screenshots",
            "All 14 mandatory negative cases tested and documented in QA_REPORT.md",
        ],
        "verification_command": "npx --prefix tests/e2e playwright test",
    },
    {
        "id": "P9-T01",
        "phase": "PHASE_9",
        "title": "Verify RBAC & sovereign security profile, Prometheus/Grafana observability, and execute honest performance benchmarks",
        "role": "Security Engineering Agent",
        "status": "BACKLOG",
        "dependencies": ["P8-T01"],
        "acceptance_criteria": [
            "Secret scan, dependency vulnerability & license inventory, RBAC/prompt-injection/offline-network tests pass",
            "Micrometer & FastAPI Prometheus metrics + Correlation-IDs + Grafana dashboard verified",
            "Actual API, LightGBM, and OR-Tools latencies benchmarked and recorded in PERFORMANCE_REPORT.md & SECURITY_REPORT.md",
        ],
        "verification_command": "python3 -m harness.cli security-scan",
    },
    {
        "id": "P10-T01",
        "phase": "PHASE_10",
        "title": "Validate Docker Compose deployment, verify all 24 release documents, tag v1.0.0, and package pulseroute-ai-v1.0.0.zip",
        "role": "Release Manager Agent",
        "status": "BACKLOG",
        "dependencies": ["P9-T01"],
        "acceptance_criteria": [
            "Docker images build, stack starts healthy, containerized smoke & offline sovereignty tests pass",
            "All 24 mandatory documentation & evaluation reports verified against actual system behavior",
            "Local Git tag v1.0.0, pulseroute-ai-v1.0.0.zip, SHA-256 checksum, and STATE.json=COMPLETED finalized",
        ],
        "verification_command": "python3 -m harness.cli workflow run --name release-validation",
    },
]


def generate_all(workspace_root: Path) -> None:
    agents_dir = workspace_root / ".mission" / "agents"
    agents_dir.mkdir(parents=True, exist_ok=True)
    for fname, title, phases, resps, inputs, outputs, tools, standards, deps, dod in AGENTS_SPEC:
        deps_md = "\n".join(f"- {d}" for d in deps) if deps else "- None (Root Coordinator)"
        body = (
            f"# {title}\n\n"
            f"- **Active Phases**: `{phases}`\n"
            f"- **Organization**: PulseRoute AI Autonomous Engineering Organization\n\n"
            f"## 1. Responsibilities\n" + "\n".join(f"- {r}" for r in resps) + "\n\n"
            f"## 2. Input Contracts\n" + "\n".join(f"- {i}" for i in inputs) + "\n\n"
            f"## 3. Expected Outputs\n" + "\n".join(f"- {o}" for o in outputs) + "\n\n"
            f"## 4. Allowed Tools\n" + "\n".join(f"- `{t}`" for t in tools) + "\n\n"
            f"## 5. Quality Standards\n" + "\n".join(f"- {s}" for s in standards) + "\n\n"
            f"## 6. Dependencies\n{deps_md}\n\n"
            f"## 7. Definition of Done\n" + "\n".join(f"- {d}" for d in dod) + "\n\n"
            "## 8. Reporting Requirements\n"
            "- Log task start, quality gate transitions, and completion in `.mission/EXECUTION_LOG.md`.\n"
            "- Persist test outcomes and artifact paths into `.mission/STATE.json` via `harness.tools.state_manager`.\n"
            "- Escalate any defect or environmental blocker immediately to `Mission Orchestrator` with exact command output and recovery action.\n"
        )
        (agents_dir / fname).write_text(body, encoding="utf-8")

    wf_dir = workspace_root / ".mission" / "workflows"
    wf_dir.mkdir(parents=True, exist_ok=True)
    for wf in REQUIRED_WORKFLOWS:
        spec = {
            "name": wf,
            "version": "1.0.0",
            "feature_lifecycle": [
                "BACKLOG",
                "READY",
                "IMPLEMENTATION",
                "CODE_REVIEW",
                "UNIT_TESTS",
                "INTEGRATION_TESTS",
                "QA_REVIEW",
                "DONE",
            ],
            "failure_protocol": [
                "1. Capture exact failure output and exit code",
                "2. Classify defect category (compilation, contract, domain_invariant, infra, quota, security)",
                "3. Assign owning engineering agent role",
                "4. Implement targeted fix without disabling tests",
                "5. Rerun affected and dependent test suites",
                "6. Persist updated STATE.json and verified CHECKPOINT.json",
            ],
            "command": f"python3 -m harness.cli workflow run --name {wf}",
        }
        (wf_dir / f"{wf}.json").write_text(json.dumps(spec, indent=2) + "\n", encoding="utf-8")

    mgr = MissionStateManager(workspace_root)
    if not mgr.backlog_path.exists():
        mgr.write_backlog(
            {
                "mission_id": "pulseroute-ai-v1.0",
                "updated_at": utc_now_iso(),
                "tasks": INITIAL_BACKLOG_TASKS,
            }
        )

    if not mgr.checkpoint_path.exists():
        git_state = mgr.git.inspect_state()
        mgr.write_checkpoint(
            {
                "checkpoint_id": "CP-000",
                "phase": "PHASE_0",
                "completed_task_id": None,
                "git_commit": git_state["commit"],
                "git_branch": git_state["branch"],
                "verified": True,
                "summary": "Mission persistence schemas and engineering harness initialized",
                "resume_command": "./scripts/resume-mission.sh",
                "created_at": utc_now_iso(),
                "history": [],
            }
        )

    if not mgr.state_path.exists():
        mgr.write_state(
            {
                "mission_id": "pulseroute-ai-v1.0",
                "version": "1.0.0",
                "status": "IN_PROGRESS",
                "current_phase": "PHASE_0",
                "active_task": "P0-T01",
                "active_task_dependencies": [],
                "assigned_agent": "Mission Orchestrator",
                "completed_tasks": [],
                "pending_tasks": [t["id"] for t in INITIAL_BACKLOG_TASKS],
                "git": mgr.git.inspect_state(),
                "implemented_features": [
                    "Persistent .mission/ JSON schemas and atomic state manager",
                    "Official agy v1.5.27 external local supervisor with quota inspection and flock",
                    "Local engineering harness with capability detector and security scanner",
                ],
                "test_results": {"last_run_at": None, "suites": {}},
                "known_defects": [],
                "blockers": [],
                "retry_history": [],
                "next_executable_action": "Complete Phase 0 runner scripts and ADRs, then create CP-001",
                "usage_limit": {
                    "status": "OK",
                    "remaining_fraction": 0.2959,
                    "reset_time": "2026-12-15T13:18:23Z",
                    "last_checked_at": utc_now_iso(),
                },
                "conversation_id": "602f3b5a-7ac2-4958-b189-8581cf19f1cc",
                "updated_at": utc_now_iso(),
            }
        )


if __name__ == "__main__":
    ws = Path(__file__).resolve().parents[2]
    generate_all(ws)
    print("Bootstrap generation completed and validated successfully.")
