"""Tests for OR-Tools CP-SAT Redistribution Optimization, CVRP Routing & Negative Cases."""
from __future__ import annotations

from optimization.evaluation import build_default_vrp_fixture
from optimization.solver import DeterministicBaselineOptimizationProvider, OrToolsOptimizationProvider
from providers.data_providers import build_mashhad_shortage_fixture


def test_mashhad_shortage_exact_acceptance_fixture():
    """
    Canonical acceptance test:
    Mashhad needs 3,200 cartons:
      - Semnan (SMN): 2,500 cartons @ 4,000 Toman = 10,000,000 Toman
      - Tehran (THR):   700 cartons @ 6,000 Toman =  4,200,000 Toman
      - Optimal total: 14,200,000 Toman
      - Baseline (Tehran-only 3,200 @ 6,000): 19,200,000 Toman
      - Savings: 5,000,000 Toman
      - Solver status: OPTIMAL (proven_optimal=True)
    """
    solver = OrToolsOptimizationProvider()
    req = build_mashhad_shortage_fixture()
    res = solver.optimize_redistribution(req)

    assert res["provider"] == "ortools"
    assert res["solver_status"] == "OPTIMAL"
    assert res["proven_optimal"] is True
    assert res["constraint_violations"] == []

    rec = res["recommended_scenario"]
    alloc_by_src = {a["source_warehouse_code"]: a["quantity_cartons"] for a in rec["allocations"]}
    assert alloc_by_src == {"SMN": 2500, "THR": 700}
    assert rec["total_cost_toman"] == 14_200_000

    base = res["baseline_comparison"]
    assert base["baseline_cost_toman"] == 19_200_000
    assert base["cost_difference_toman"] == 5_000_000
    assert base["savings_percent"] > 25.0

    # Multi-scenario comparison must be present
    assert isinstance(res["alternative_scenarios"], list)
    assert len(res["alternative_scenarios"]) >= 1


def test_greedy_baseline_provider_comparison():
    req = build_mashhad_shortage_fixture()
    ortools_res = OrToolsOptimizationProvider().optimize_redistribution(req)
    greedy_res = DeterministicBaselineOptimizationProvider().optimize_redistribution(req)

    assert greedy_res["provider"] == "greedy_baseline"
    assert greedy_res["solver_status"] in ("OPTIMAL", "FEASIBLE")
    assert ortools_res["recommended_scenario"]["total_cost_toman"] <= greedy_res["recommended_scenario"]["total_cost_toman"]


def test_vrp_routing_solver():
    solver = OrToolsOptimizationProvider()
    vrp_req = build_default_vrp_fixture()
    res = solver.optimize_routes(vrp_req)

    assert res["provider"] == "ortools"
    assert res["solver_status"] in ("OPTIMAL", "FEASIBLE")
    assert res["total_distance_km"] > 0
    assert res["total_cost_toman"] > 0
    assert len(res["routes"]) >= 1

    # Verify all stops are served and vehicle capacities are respected
    served_stops = set()
    for route in res["routes"]:
        assert route["loaded_cartons"] <= route["capacity_cartons"]
        for stop in route["stops"]:
            served_stops.add(stop["stop_code"])
    expected_stops = {s["stop_code"] for s in vrp_req["stops"]}
    assert served_stops == expected_stops


def test_infeasible_redistribution_detection():
    solver = OrToolsOptimizationProvider()
    req = {
        "destination_warehouse": "MSH",
        "product_sku": "PRD-001",
        "required_shortage_cartons": 10_000,
        "destination_free_capacity_cartons": 50_000,
        "max_delivery_hours": 15.0,
        "time_limit_seconds": 2.0,
        "sources": [
            {
                "warehouse_code": "SMN",
                "on_hand_cartons": 1500,
                "reserved_cartons": 200,
                "safety_stock_cartons": 500,
                "cost_per_carton_toman": 4000,
                "fixed_vehicle_cost_toman": 0,
                "vehicle_capacity_cartons": 1000,
                "available_vehicles": 2,
                "distance_km": 675.0,
                "transit_hours": 9.5,
            }
        ],
    }
    res = solver.optimize_redistribution(req)
    assert res["solver_status"] == "INFEASIBLE"
    assert res["proven_optimal"] is False
    assert len(res["constraint_violations"]) > 0


def test_invalid_input_redistribution_detection():
    solver = OrToolsOptimizationProvider()
    req = {
        "destination_warehouse": "MSH",
        "product_sku": "PRD-001",
        "required_shortage_cartons": -50,
        "sources": [],
    }
    res = solver.optimize_redistribution(req)
    assert res["solver_status"] == "INVALID_INPUT"
    assert len(res["constraint_violations"]) >= 2
