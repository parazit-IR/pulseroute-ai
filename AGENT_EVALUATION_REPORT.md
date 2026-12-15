# PulseRoute AI — Controlled AI Agent & Bilingual RAG Evaluation Report

## 1. Architecture Summary
PulseRoute AI uses a **controlled 13-step operational decision-support state machine** (`ai-service/agents/orchestrator.py`) paired with **12 typed read-only/analytical tools** (`ai-service/agents/tools.py`) and a **bilingual sovereign RAG store** (`ai-service/rag/`).

## 2. Bilingual SOP Knowledge Base (9 Synthetic Domains)
All 9 policies are synthetic bilingual (Persian + English) documents for fictional *Parsian Pakhsh Co.* (`is_synthetic=true`):
1. `POL-TRF-001`: Emergency Inter-Warehouse Transfer & Mashhad Replenishment SOP
2. `POL-INV-002`: Inventory Safety Stock & Reservation Policy
3. `POL-HITL-003`: Human-in-the-Loop Manager Approval & Separation of Duties
4. `POL-FLT-004`: Fleet Dispatch, Cold-Chain & Vehicle Allocation Policy
5. `POL-ML-005`: Demand Forecasting Governance & Model Degradation Protocol
6. `POL-ANM-006`: Transport Cost Anomaly & Fraud Escalation Policy
7. `POL-SEC-007`: Sovereign On-Premise AI & Offline Network Security Policy
8. `POL-PRM-008`: Seasonal Promotion & Ramadan/Nowruz Surge Planning SOP
9. `POL-SLA-009`: SLA, Stockout Penalty & Customer Priority Tiering Policy

## 3. Verified Operating Profiles

| Profile | LLM Provider | Model | Deterministic Mock | Verified Result |
|---|---|---|---|---|
| `DEMO` | `mock` | `qwen2.5:7b` (metadata) | `true` | Verified in 14-step Mashhad integration test (`3` tool calls, `fact_validation_passed: true`, created `REC-MSH-*`) |
| `LOCAL-AI` | `ollama` | `qwen2.5:7b` (live local Ollama) | `false` | Verified live Persian Mashhad query on `127.0.0.1:11434` (`3` tool calls, `2` SOP citations, `fact_validation_passed: true`) |
| `TEST` | `mock` | `deterministic-test` | `true` | Verified in `ai-service/tests/test_agent_and_rag.py` (`7/7` passed) |

## 4. Safety & Grounding Controls Verified
- **Prompt Injection Defense**: Both English & Persian jailbreak/HITL-bypass prompts trigger `REFUSED_INJECTION` before any tool invocation.
- **Numerical Fact Validation**: Hallucinated costs or quantities in LLM output are detected and replaced with deterministic tool outputs.
- **No Direct Execution**: The AI agent can only create `PENDING_APPROVAL` recommendations (`requires_human_approval: true`); it can never approve or execute inventory transfers.
