"""
Before-and-After Real OR-Tools Policy Enforcement Verification Script.

Imports the real `OrToolsOptimizationProvider`, `build_mashhad_shortage_fixture`, and
`policy.engine` from `ai-service/`, executes six exact optimization comparisons with
real CP-SAT solving, and writes structured results to:
  reports/policy_enforcement_verification.json
"""
from __future__ import annotations

import json
import sys
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Dict, List

REPO_ROOT = Path(__file__).resolve().parents[2]
AI_SERVICE_DIR = REPO_ROOT / "ai-service"
REPORT_PATH = REPO_ROOT / "reports" / "policy_enforcement_verification.json"

if str(AI_SERVICE_DIR) not in sys.path:
    sys.path.insert(0, str(AI_SERVICE_DIR))

from optimization.solver import OrToolsOptimizationProvider  # noqa: E402
from policy.engine import resolve_blocked_warehouses  # noqa: E402
from providers.data_providers import build_mashhad_shortage_fixture  # noqa: E402


def _outbound_map(res: Dict[str, Any]) -> Dict[str, int]:
    rec = res.get("recommended_scenario")
    if not rec:
        return {}
    out: Dict[str, int] = {}
    for alloc in rec.get("allocations", []):
        src = str(alloc["source_warehouse_code"]).upper()
        out[src] = out.get(src, 0) + int(alloc["quantity_cartons"])
    return out


def _yzd_source(transferable_cartons: int) -> Dict[str, Any]:
    veh_cap = 1000
    return {
        "warehouse_code": "YZD",
        "on_hand_cartons": transferable_cartons + 500,
        "reserved_cartons": 0,
        "safety_stock_cartons": 500,
        "cost_per_carton_toman": 7000,
        "fixed_vehicle_cost_toman": 0,
        "vehicle_capacity_cartons": veh_cap,
        "available_vehicles": max(1, (transferable_cartons + veh_cap - 1) // veh_cap),
        "distance_km": 950.0,
        "transit_hours": 14.0,
        "cold_chain_capable": True,
    }


def _policy(code: str, warehouse_codes: List[str], src_doc: str) -> Dict[str, Any]:
    return {
        "policy_code": code,
        "policy_version": 1,
        "source_document_code": src_doc,
        "policy_type": "WAREHOUSE_OUTBOUND_BLOCK",
        "warehouse_codes": warehouse_codes,
        "action": "DENY",
        "priority": "MANDATORY",
        "scope": "ALL_OUTBOUND_GOODS",
        "status": "ACTIVE",
    }


def _summarize_case(
    case_id: str,
    title: str,
    policies: List[Dict[str, Any]],
    res: Dict[str, Any],
    checks: Dict[str, bool],
) -> Dict[str, Any]:
    blocked_map, applied = resolve_blocked_warehouses(policies)
    rec = res.get("recommended_scenario")
    return {
        "case_id": case_id,
        "title": title,
        "passed": all(checks.values()),
        "checks": checks,
        "solver_status": res.get("solver_status"),
        "feasibility_status": res.get("feasibility_status"),
        "proven_optimal": bool(res.get("proven_optimal", False)),
        "solve_duration_ms": res.get("solve_duration_ms"),
        "allocations_by_warehouse": _outbound_map(res),
        "total_cost_toman": int(rec["total_cost_toman"]) if rec else 0,
        "baseline_cost_toman": (
            int(res["baseline_comparison"]["baseline_cost_toman"])
            if res.get("baseline_comparison")
            else None
        ),
        "cost_savings_toman": (
            int(res["baseline_comparison"]["cost_difference_toman"])
            if res.get("baseline_comparison")
            else None
        ),
        "fulfilled_cartons": int(res.get("fulfilled_cartons", 0)),
        "unfulfilled_shortage_cartons": int(res.get("unfulfilled_shortage_cartons", 0)),
        "blocked_warehouses": sorted(blocked_map.keys()),
        "permitted_alternative_warehouses": res.get("permitted_alternative_warehouses", []),
        "applied_policies": res.get("applied_policies", applied),
        "explanation_en": res.get("explanation_en"),
        "explanation_fa": res.get("explanation_fa"),
    }


def run_verification() -> Dict[str, Any]:
    solver = OrToolsOptimizationProvider()
    cases: List[Dict[str, Any]] = []

    # 1. Unrestricted Mashhad baseline
    req1 = build_mashhad_shortage_fixture()
    res1 = solver.optimize_redistribution(req1)
    a1 = _outbound_map(res1)
    cases.append(
        _summarize_case(
            "case_01_unrestricted_baseline",
            "Unrestricted Mashhad baseline (SMN=2500, THR=700, 14.2M Toman)",
            [],
            res1,
            {
                "solver_optimal": res1["solver_status"] == "OPTIMAL",
                "feasible": res1["feasibility_status"] == "FEASIBLE",
                "smn_2500": a1.get("SMN") == 2500,
                "thr_700": a1.get("THR") == 700,
                "total_cost_14_2m": res1["recommended_scenario"]["total_cost_toman"] == 14_200_000,
                "baseline_19_2m": res1["baseline_comparison"]["baseline_cost_toman"] == 19_200_000,
                "savings_5m": res1["baseline_comparison"]["cost_difference_toman"] == 5_000_000,
            },
        )
    )

    # 2. Tehran-only blocked
    pol2 = [_policy("POL-EMB-THR", ["THR", "THR-DC"], "POL-EMB-THR")]
    req2 = build_mashhad_shortage_fixture()
    req2["active_policies"] = pol2
    res2 = solver.optimize_redistribution(req2)
    a2 = _outbound_map(res2)
    cases.append(
        _summarize_case(
            "case_02_tehran_only_blocked",
            "Tehran-only blocked (THR=0, SMN=2500, unfulfilled=700)",
            pol2,
            res2,
            {
                "partial_status": res2["feasibility_status"] == "PARTIAL_FULFILLMENT",
                "thr_zero": a2.get("THR", 0) == 0 and a2.get("THR-DC", 0) == 0,
                "smn_2500": a2.get("SMN") == 2500,
                "unfulfilled_700": res2["unfulfilled_shortage_cartons"] == 700,
            },
        )
    )

    # 3. Semnan-only blocked
    pol3 = [_policy("POL-EMB-SMN", ["SMN"], "POL-EMB-SMN")]
    req3 = build_mashhad_shortage_fixture()
    req3["active_policies"] = pol3
    res3 = solver.optimize_redistribution(req3)
    a3 = _outbound_map(res3)
    cases.append(
        _summarize_case(
            "case_03_semnan_only_blocked",
            "Semnan-only blocked (SMN=0, THR=3200, FEASIBLE)",
            pol3,
            res3,
            {
                "solver_optimal": res3["solver_status"] == "OPTIMAL",
                "feasible": res3["feasibility_status"] == "FEASIBLE",
                "smn_zero": a3.get("SMN", 0) == 0,
                "thr_3200": a3.get("THR") == 3200,
                "unfulfilled_zero": res3["unfulfilled_shortage_cartons"] == 0,
            },
        )
    )

    # 4. Both Tehran & Semnan blocked on canonical 2-source fixture
    pol4 = [_policy("POL-EMB-010", ["THR", "THR-DC", "SMN"], "POL-EMB-010")]
    req4 = build_mashhad_shortage_fixture()
    req4["active_policies"] = pol4
    res4 = solver.optimize_redistribution(req4)
    a4 = _outbound_map(res4)
    cases.append(
        _summarize_case(
            "case_04_both_blocked_canonical",
            "Both Tehran & Semnan blocked on canonical 2-source fixture (INFEASIBLE, unfulfilled=3200)",
            pol4,
            res4,
            {
                "solver_infeasible": res4["solver_status"] == "INFEASIBLE",
                "feasibility_infeasible": res4["feasibility_status"] == "INFEASIBLE",
                "no_recommended_scenario": res4["recommended_scenario"] is None,
                "smn_zero": a4.get("SMN", 0) == 0,
                "thr_zero": a4.get("THR", 0) == 0,
                "unfulfilled_3200": res4["unfulfilled_shortage_cartons"] == 3200,
            },
        )
    )

    # 5. Both blocked with full permitted alternative (YZD=4000 transferable)
    req5 = build_mashhad_shortage_fixture()
    req5["sources"] = [*req5["sources"], _yzd_source(4000)]
    req5["active_policies"] = pol4
    res5 = solver.optimize_redistribution(req5)
    a5 = _outbound_map(res5)
    cases.append(
        _summarize_case(
            "case_05_both_blocked_full_alternative",
            "Both blocked with permitted alternative (YZD=4000 transferable -> YZD=3200, FEASIBLE)",
            pol4,
            res5,
            {
                "solver_optimal": res5["solver_status"] == "OPTIMAL",
                "feasible": res5["feasibility_status"] == "FEASIBLE",
                "smn_zero": a5.get("SMN", 0) == 0,
                "thr_zero": a5.get("THR", 0) == 0,
                "yzd_3200": a5.get("YZD") == 3200,
                "unfulfilled_zero": res5["unfulfilled_shortage_cartons"] == 0,
            },
        )
    )

    # 6. Both blocked with partial permitted alternative (YZD=1500 transferable)
    req6 = build_mashhad_shortage_fixture()
    req6["sources"] = [*req6["sources"], _yzd_source(1500)]
    req6["active_policies"] = pol4
    res6 = solver.optimize_redistribution(req6)
    a6 = _outbound_map(res6)
    cases.append(
        _summarize_case(
            "case_06_both_blocked_partial_alternative",
            "Both blocked with partial alternative (YZD=1500 transferable -> YZD=1500, unfulfilled=1700)",
            pol4,
            res6,
            {
                "solver_partial": res6["solver_status"] == "PARTIAL",
                "partial_fulfillment": res6["feasibility_status"] == "PARTIAL_FULFILLMENT",
                "smn_zero": a6.get("SMN", 0) == 0,
                "thr_zero": a6.get("THR", 0) == 0,
                "yzd_1500": a6.get("YZD") == 1500,
                "fulfilled_1500": res6["fulfilled_cartons"] == 1500,
                "unfulfilled_1700": res6["unfulfilled_shortage_cartons"] == 1700,
            },
        )
    )

    all_passed = all(c["passed"] for c in cases)
    report: Dict[str, Any] = {
        "generated_at": datetime.now(timezone.utc).isoformat(),
        "solver": "ortools_cp_sat",
        "is_synthetic": True,
        "overall_passed": all_passed,
        "total_cases": len(cases),
        "passed_cases": sum(1 for c in cases if c["passed"]),
        "cases": cases,
    }

    REPORT_PATH.parent.mkdir(parents=True, exist_ok=True)
    REPORT_PATH.write_text(json.dumps(report, indent=2, ensure_ascii=False), encoding="utf-8")
    return report


if __name__ == "__main__":
    rep = run_verification()
    print(f"Policy Enforcement Verification: {rep['passed_cases']}/{rep['total_cases']} passed")
    print(f"Report written to: {REPORT_PATH}")
    for c in rep["cases"]:
        status = "PASS" if c["passed"] else "FAIL"
        print(
            f"  [{status}] {c['case_id']}: status={c['solver_status']}/{c['feasibility_status']} "
            f"allocs={c['allocations_by_warehouse']} cost={c['total_cost_toman']} "
            f"unfulfilled={c['unfulfilled_shortage_cartons']}"
        )
    sys.exit(0 if rep["overall_passed"] else 1)
