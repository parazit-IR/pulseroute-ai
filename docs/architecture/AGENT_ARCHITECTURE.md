# Controlled AI Agent &Autonomous Engineering Architecture (`AGENT_ARCHITECTURE.md`)

> **Important Distinction**: PulseRoute AI distinguishes strictly between:
> 1. **The Build-Time Autonomous Software Engineering Organization** (19 specialist engineering roles defined in `.mission/agents/` and orchestrated via `.mission/STATE.json`, `harness/`, and Antigravity subagents to build and verify this repository), and
> 2. **The Runtime Operational Decision-Support AI Agent** (`ai-service/agents/`), a bounded, tool-driven logistics assistant deployed inside PulseRoute AI for distribution managers.

## 1. Runtime Operational AI Decision-Support State Machine
The runtime AI assistant executes an explicit, bounded **13-step state machine**:

```mermaid
stateDiagram-v2
    [*] --> ReceiveQuery
    ReceiveQuery --> GuardrailAndIntent: Prompt-injection scan & RBAC check
    GuardrailAndIntent --> RetrieveOperationalData: Allowed intent
    GuardrailAndIntent --> SafeRefusal: Blocked injection / unauthorized scope
    RetrieveOperationalData --> RunForecastingTools: get_inventory / get_warehouse_status / get_sales_history
    RunForecastingTools --> RunOptimizationTools: forecast_demand / detect_stockout_risk / detect_transport_anomaly
    RunOptimizationTools --> RetrievePoliciesRAG: optimize_inventory_transfer / optimize_routes / compare_scenarios
    RetrievePoliciesRAG --> ValidateToolOutputs: retrieve_policy (pgvector + RBAC filter)
    ValidateToolOutputs --> SynthesizeResponse: Compare cost vs service-level scenarios
    SynthesizeResponse --> HallucinationFactCheck: Ollama (qwen2.5:7b) / OpenAI-Compat / MockLlmProvider
    HallucinationFactCheck --> ProposePendingRecommendation: Deterministic numerical cost & carton verification
    ProposePendingRecommendation --> PersistAuditTrace: status=PENDING_APPROVAL (never self-approved)
    PersistAuditTrace --> [*]
    SafeRefusal --> PersistAuditTrace
```

## 2. Typed Tool Allowlist (12 Tools)
The runtime agent has **no shell access, no direct SQL write access, and no arbitrary outbound HTTP tool**. It may invoke only the 12 typed, schema-validated tools:
1. `get_inventory`
2. `get_warehouse_status`
3. `get_sales_history`
4. `forecast_demand`
5. `detect_stockout_risk`
6. `detect_transport_anomaly`
7. `optimize_inventory_transfer`
8. `optimize_vehicle_allocation`
9. `optimize_routes`
10. `compare_scenarios`
11. `retrieve_policy`
12. `explain_recommendation`

## 3. Defense-in-Depth Guardrails
- **Prompt Injection Defense**: Both user inputs and retrieved RAG chunks are scanned for instruction-override patterns (`ignore previous instructions`, `system prompt`, `auto-approve`, `drop table`, `execute transfer without approval`) and wrapped inside untrusted data delimiters.
- **Deterministic Numerical Fact Verification**: Every financial figure (Toman) and transfer quantity (cartons) comes exclusively from OR-Tools, LightGBM, or database records. The fact validator cross-checks generated summaries against tool outputs and flags/corrects any ungrounded numerical claim.
- **Mandatory Human Approval**: When `createPendingRecommendation=true`, the agent can create at most a `PENDING_APPROVAL` record (`createdByAi=true`). Only an authenticated human `LOGISTICS_MANAGER` or `ADMIN` can approve execution.

## 4. Build-Time Autonomous Engineering Organization (`.mission/agents/`)
All 19 engineering roles (`01-mission-orchestrator.md` through `19-release-manager.md`) define explicit responsibilities, input/output contracts, allowed tools, quality gates, dependencies, and Definition of Done, backed by the 20 executable workflows in `.mission/workflows/` and `harness/workflows/runner.py`.
