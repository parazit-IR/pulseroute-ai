# PulseRoute AI v1.0.0 — Release Notes

**Target Event**: Golrang Innovation Award — Challenge 9: Distribution and Logistics  
**Release Tag**: `v1.0.0`  
**Archive**: `pulseroute-ai-v1.0.0.zip` (with `pulseroute-ai-v1.0.0.zip.sha256`)

> **Synthetic Data Disclaimer**: PulseRoute AI v1.0.0 operates 100% on reproducible synthetic data representing a fictional Iranian FMCG distribution network ("Parsian Pakhsh Co." — شرکت پخش پارسیان). No real Golrang systems, confidential company databases, or paid external APIs are accessed or claimed.

## Highlights
1. **End-to-End Mashhad Shortage Crisis Resolution**: Verified across all 14 operational steps—from simulated demand surge and LightGBM forecasting (`9.13% WAPE`) through OR-Tools CP-SAT optimal redistribution (`14.2M` vs `19.2M Toman`, saving `5.0M Toman`), bilingual RAG policy citation, controlled AI recommendation drafting, Logistics Manager HITL approval, inventory & shipment execution, alert resolution, and immutable audit logging.
2. **Sovereign On-Premise Ready**: Runs 100% offline with `APP_ALLOW_EXTERNAL_NETWORK=false`, offline Iran GeoJSON maps, local 384-dim embeddings, PostgreSQL `pgvector`, and verified live local Ollama `qwen2.5:7b` (`LOCAL-AI` profile).
3. **Bilingual Enterprise UI**: Full Persian (RTL) and English (LTR) React + TypeScript dashboard covering all 18 operational screens + LoginPage, verified live in headless Google Chrome via Playwright.
4. **Honest Quality & Performance**: 57+ automated unit/integration/security tests passing, 0 critical/high security findings across 359 files, and sub-30ms p95 API/OR-Tools/RAG latencies.
