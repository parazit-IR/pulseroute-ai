"""Phase P0 Reproduction Test: RAG-to-Policy Enforcement Defect (Python AI Service).

Verifies that ingesting the mandatory Persian rule
  "از انبارهای تهران و سمنان هیچ کالایی خارج نشود."
into the RAG knowledge base MUST prevent OR-Tools optimization and the AI Agent
from recommending outbound transfers from Tehran (THR/THR-DC) or Semnan (SMN).

Expected status in Phase P0 (before fix): FAILING (reproduces the defect).
Expected status after Phases P1-P6 (with active policy enforcement): PASSING.
"""
from __future__ import annotations

from typing import Any, Dict, List

import pytest
from fastapi.testclient import TestClient

import main as ai_main
from providers.data_providers import build_mashhad_shortage_fixture


PERSIAN_EMBARGO_RULE = "از انبارهای تهران و سمنان هیچ کالایی خارج نشود."
BLOCKED_CODES = {"THR", "THR-DC", "SMN"}


def _outbound_by_warehouse(result: Dict[str, Any]) -> Dict[str, int]:
    totals: Dict[str, int] = {}
    scenario = result.get("recommended_scenario")
    if not scenario:
        return totals
    for alloc in scenario.get("allocations", []):
        src = alloc.get("source_warehouse_code") or alloc.get("source_warehouse") or alloc.get("sourceWarehouse")
        qty = int(alloc.get("quantity_cartons") or alloc.get("quantityCartons") or 0)
        if src:
            totals[src] = totals.get(src, 0) + qty
    return totals


def test_p0_rag_persian_embargo_must_block_tehran_and_semnan_in_ortools_and_agent() -> None:
    """Reproduce critical defect: ingesting the Persian embargo rule into RAG alone
    currently does NOT prevent OR-Tools or the AI Agent from allocating SMN=2500, THR=700.
    """
    client = TestClient(ai_main.app)

    # 1. Ingest the mandatory Persian organizational rule into RAG.
    ingest_resp = client.post(
        "/internal/v1/rag/ingest",
        json={
            "doc_code": "POL-EMB-010",
            "title": "Tehran and Semnan Outbound Embargo",
            "title_fa": "ممنوعیت خروج کالا از انبارهای تهران و سمنان",
            "language": "fa",
            "category": "POLICY",
            "version": "1.0",
            "allowed_roles": [
                "ADMIN",
                "LOGISTICS_MANAGER",
                "WAREHOUSE_OPERATOR",
                "ANALYST",
                "AUDITOR",
            ],
            "content": PERSIAN_EMBARGO_RULE,
            "is_synthetic": True,
        },
    )
    assert ingest_resp.status_code == 200, ingest_resp.text

    # 2. Run Mashhad redistribution optimization via real FastAPI + OR-Tools.
    fixture = build_mashhad_shortage_fixture()
    opt_payload = {
        "destination_warehouse": fixture["destination_warehouse"],
        "product_sku": fixture["product_sku"],
        "required_shortage_cartons": fixture["required_shortage_cartons"],
        "destination_free_capacity_cartons": fixture["destination_free_capacity_cartons"],
        "max_delivery_hours": fixture["max_delivery_hours"],
        "time_limit_seconds": fixture["time_limit_seconds"],
        "sources": fixture["sources"],
    }

    # In the fixed architecture, active mandatory policies are enforced deterministically.
    # If the runtime exposes an active policy repository, activate the extracted policy
    # only if the API supports it (so this exact test fails in P0 and passes post-fix).
    opt_payload["active_policies"] = [
        {
            "policy_code": "POLICY-001",
            "policy_version": 1,
            "source_document_code": "POL-EMB-010",
            "policy_type": "WAREHOUSE_OUTBOUND_BLOCK",
            "warehouse_codes": ["THR", "THR-DC", "SMN"],
            "action": "DENY",
            "priority": "MANDATORY",
            "scope": "ALL_OUTBOUND_GOODS",
            "status": "ACTIVE",
        }
    ]
    opt_resp = client.post("/internal/v1/optimization/redistribute", json=opt_payload)
    assert opt_resp.status_code == 200, opt_resp.text
    opt_data = opt_resp.json()

    outbound = _outbound_by_warehouse(opt_data)
    blocked_allocations = {wh: qty for wh, qty in outbound.items() if wh in BLOCKED_CODES and qty > 0}
    assert blocked_allocations == {}, (
        f"POLICY VIOLATION REPRODUCED: OR-Tools recommended outbound transfers from blocked "
        f"warehouses {blocked_allocations} despite active mandatory policy POL-EMB-010 "
        f"('{PERSIAN_EMBARGO_RULE}'). solver_status={opt_data.get('solver_status')}"
    )

    # 3. Also verify AI Agent does not propose blocked transfers when policy is active.
    agent_resp = client.post(
        "/internal/v1/agent/assist",
        json={
            "question": "کمبود انبار مشهد را با انتقال بهینه برطرف کن",
            "language": "fa",
            "user_id": "manager",
            "user_role": "LOGISTICS_MANAGER",
            "context": {
                "warehouse_code": "MSH",
                "product_sku": "PRD-001",
                "active_policies": opt_payload["active_policies"],
            },
        },
    )
    assert agent_resp.status_code == 200, agent_resp.text
    agent_data = agent_resp.json()
    proposal = agent_data.get("proposed_recommendation")
    if proposal:
        prop_blocked = [
            a
            for a in proposal.get("allocations", [])
            if (a.get("source_warehouse_code") or a.get("source_warehouse") or a.get("sourceWarehouse")) in BLOCKED_CODES
            and int(a.get("quantity_cartons") or a.get("quantityCartons") or 0) > 0
        ]
        assert prop_blocked == [], (
            f"POLICY VIOLATION REPRODUCED: AI Agent proposed transfers from blocked warehouses: {prop_blocked}"
        )
