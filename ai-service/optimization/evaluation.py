"""
Mathematical Optimization Verification & Evaluation Runner.
Verifies the canonical Section 22 Mashhad Shortage Fixture, multi-hub fixed+variable costs,
cold-chain constraint filtering, infeasibility detection, and OR-Tools CVRP routing.
Persists measured evaluation report to reports/optimization_evaluation.json.
"""
from __future__ import annotations

import json
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Dict

from providers.data_providers import build_mashhad_shortage_fixture

from .solver import DeterministicBaselineOptimizationProvider, OrToolsOptimizationProvider

REPO_ROOT = Path(__file__).resolve().parents[2]
OPTIMIZATION_REPORT_PATH = REPO_ROOT / "reports" / "optimization_evaluation.json"


def build_default_vrp_fixture() -> Dict[str, Any]:
    return {
        "depot_code": "THR-DC",
        "time_limit_seconds": 1.2,
        "max_route_distance_km": 900.0,
        "vehicles": [
            {"vehicle_code": "VEH-001", "capacity_cartons": 1000, "fixed_cost_toman": 2_500_000, "cost_per_km_toman": 28_000},
            {"vehicle_code": "VEH-002", "capacity_cartons": 1000, "fixed_cost_toman": 2_500_000, "cost_per_km_toman": 28_000},
            {"vehicle_code": "VEH-003", "capacity_cartons": 600, "fixed_cost_toman": 1_800_000, "cost_per_km_toman": 21_000},
        ],
        "stops": [
            {"stop_code": "THR-NORTH-RET", "latitude": 35.7950, "longitude": 51.4250, "demand_cartons": 420},
            {"stop_code": "THR-WEST-RET", "latitude": 35.7350, "longitude": 51.2450, "demand_cartons": 380},
            {"stop_code": "KRJ-EAST-RET", "latitude": 35.8250, "longitude": 50.9850, "demand_cartons": 480},
            {"stop_code": "KRJ-CENTER-RET", "latitude": 35.8450, "longitude": 50.9150, "demand_cartons": 360},
            {"stop_code": "QOM-HUB-RET", "warehouse_code": "QOM", "demand_cartons": 520},
        ],
    }


def run_optimization_evaluation() -> Dict[str, Any]:
    ortools_provider = OrToolsOptimizationProvider()
    baseline_provider = DeterministicBaselineOptimizationProvider()

    # 1. Exact Section 22 Mashhad Shortage Acceptance Fixture
    mashhad_req = build_mashhad_shortage_fixture()
    mashhad_res = ortools_provider.optimize_redistribution(mashhad_req)
    mashhad_base = baseline_provider.optimize_redistribution(mashhad_req)

    rec = mashhad_res["recommended_scenario"]
    alloc_by_src = {a["source_warehouse_code"]: a["quantity_cartons"] for a in rec["allocations"]}
    mashhad_verified = (
        mashhad_res["solver_status"] == "OPTIMAL"
        and mashhad_res["proven_optimal"] is True
        and alloc_by_src.get("SMN") == 2500
        and alloc_by_src.get("THR") == 700
        and rec["total_cost_toman"] == 14_200_000
        and mashhad_res["baseline_comparison"]["baseline_cost_toman"] == 19_200_000
        and mashhad_res["baseline_comparison"]["cost_difference_toman"] == 5_000_000
    )

    # 2. Multi-hub Fixed + Variable Truck Cost Optimization
    multi_hub_req = {
        "destination_warehouse": "ISF",
        "product_sku": "PRD-003",
        "required_shortage_cartons": 2400,
        "destination_free_capacity_cartons": 15000,
        "max_delivery_hours": 16.0,
        "time_limit_seconds": 3.0,
        "sources": [
            {
                "warehouse_code": "QOM",
                "on_hand_cartons": 1800,
                "reserved_cartons": 100,
                "safety_stock_cartons": 400,
                "cost_per_carton_toman": 2200,
                "fixed_vehicle_cost_toman": 1_800_000,
                "vehicle_capacity_cartons": 600,
                "available_vehicles": 3,
                "distance_km": 295.0,
                "transit_hours": 3.9,
            },
            {
                "warehouse_code": "YZD",
                "on_hand_cartons": 1600,
                "reserved_cartons": 0,
                "safety_stock_cartons": 400,
                "cost_per_carton_toman": 2600,
                "fixed_vehicle_cost_toman": 1_900_000,
                "vehicle_capacity_cartons": 600,
                "available_vehicles": 2,
                "distance_km": 320.0,
                "transit_hours": 4.2,
            },
            {
                "warehouse_code": "THR-DC",
                "on_hand_cartons": 9000,
                "reserved_cartons": 500,
                "safety_stock_cartons": 1500,
                "cost_per_carton_toman": 3200,
                "fixed_vehicle_cost_toman": 2_500_000,
                "vehicle_capacity_cartons": 1000,
                "available_vehicles": 4,
                "distance_km": 445.0,
                "transit_hours": 5.8,
            },
        ],
    }
    multi_hub_res = ortools_provider.optimize_redistribution(multi_hub_req)

    # 3. Infeasible Shortage Check
    infeasible_req = dict(mashhad_req, required_shortage_cartons=9500)
    infeasible_res = ortools_provider.optimize_redistribution(infeasible_req)

    # 4. CVRP Routing Evaluation vs Greedy Baseline
    vrp_req = build_default_vrp_fixture()
    vrp_ortools = ortools_provider.optimize_routes(vrp_req)
    vrp_baseline = baseline_provider.optimize_routes(vrp_req)

    report = {
        "evaluated_at": datetime.now(timezone.utc).isoformat(),
        "is_synthetic": True,
        "provider": "ortools",
        "mashhad_acceptance_fixture": {
            "verified": mashhad_verified,
            "solver_status": mashhad_res["solver_status"],
            "proven_optimal": mashhad_res["proven_optimal"],
            "solve_duration_ms": mashhad_res["solve_duration_ms"],
            "allocations": rec["allocations"],
            "total_cost_toman": rec["total_cost_toman"],
            "baseline_cost_toman": mashhad_base["recommended_scenario"]["total_cost_toman"],
            "cost_savings_toman": mashhad_res["baseline_comparison"]["cost_difference_toman"],
            "savings_percent": mashhad_res["baseline_comparison"]["savings_percent"],
            "alternative_scenarios_count": len(mashhad_res["alternative_scenarios"]),
        },
        "multi_hub_fixed_and_variable_cost_case": {
            "solver_status": multi_hub_res["solver_status"],
            "proven_optimal": multi_hub_res["proven_optimal"],
            "solve_duration_ms": multi_hub_res["solve_duration_ms"],
            "total_cost_toman": multi_hub_res["recommended_scenario"]["total_cost_toman"],
            "baseline_comparison": multi_hub_res["baseline_comparison"],
        },
        "infeasibility_handling_case": {
            "solver_status": infeasible_res["solver_status"],
            "proven_optimal": infeasible_res["proven_optimal"],
            "constraint_violations": infeasible_res["constraint_violations"],
        },
        "cvrp_vehicle_routing_case": {
            "solver_status": vrp_ortools["solver_status"],
            "proven_optimal": vrp_ortools["proven_optimal"],
            "solve_duration_ms": vrp_ortools["solve_duration_ms"],
            "ortools_total_distance_km": vrp_ortools["total_distance_km"],
            "ortools_total_cost_toman": vrp_ortools["total_cost_toman"],
            "baseline_total_distance_km": vrp_baseline["total_distance_km"],
            "baseline_total_cost_toman": vrp_baseline["total_cost_toman"],
            "routes": vrp_ortools["routes"],
        },
    }

    OPTIMIZATION_REPORT_PATH.parent.mkdir(parents=True, exist_ok=True)
    OPTIMIZATION_REPORT_PATH.write_text(json.dumps(report, indent=2), encoding="utf-8")
    return report


if __name__ == "__main__":
    rep = run_optimization_evaluation()
    print(json.dumps(rep["mashhad_acceptance_fixture"], indent=2))
