"""
Mathematical Optimization Engine using Google OR-Tools:
1. CP-SAT (ortools.sat.python.cp_model) for exact integer inventory redistribution, vehicle count allocation,
   and multi-scenario cost/service trade-off optimization in integer Toman.
2. Routing Solver (ortools.constraint_solver.pywrapcp) for Capacitated Vehicle Routing Problem (CVRP).
3. DeterministicBaselineOptimizationProvider (Single-source / largest-stock greedy heuristic baseline).

Strictly distinguishes OPTIMAL (proven_optimal=True) vs FEASIBLE (proven_optimal=False), INFEASIBLE, TIMEOUT, INVALID_INPUT.
"""
from __future__ import annotations

import math
import time
import uuid
from typing import Any, Dict, List, Optional, Tuple

from ortools.constraint_solver import pywrapcp, routing_enums_pb2
from ortools.sat.python import cp_model

from policy.engine import resolve_blocked_warehouses
from providers.data_providers import HUB_MAP, compute_corridor_metrics
from providers.ports import OptimizationProvider, ProviderMetadata


def _compute_transferable(src: Dict[str, Any]) -> int:
    if "on_hand_cartons" in src:
        on_hand = int(src.get("on_hand_cartons", 0))
        reserved = int(src.get("reserved_cartons", 0))
        safety = int(src.get("safety_stock_cartons", 0))
        return max(0, on_hand - reserved - safety)
    return max(0, int(src.get("transferable_cartons", 0)))


def _validate_redistribution_request(request: Dict[str, Any]) -> Tuple[Optional[int], List[str]]:
    violations: List[str] = []
    if not isinstance(request, dict):
        return None, ["Request payload must be a JSON object."]

    shortage = request.get("required_shortage_cartons")
    if shortage is None and "forecast_demand_cartons" in request:
        shortage = (
            int(request.get("forecast_demand_cartons", 0))
            - int(request.get("available_cartons", 0))
            - int(request.get("inbound_cartons", 0))
        )
    if shortage is None or int(shortage) <= 0:
        violations.append(f"required_shortage_cartons must be a positive integer; got {shortage!r}.")

    free_cap = int(request.get("destination_free_capacity_cartons", 1_000_000))
    if free_cap < 0:
        violations.append("destination_free_capacity_cartons cannot be negative.")

    max_hours = float(request.get("max_delivery_hours", 48.0))
    if max_hours <= 0:
        violations.append("max_delivery_hours must be > 0.")

    time_limit = float(request.get("time_limit_seconds", 5.0))
    if time_limit <= 0:
        violations.append("time_limit_seconds must be > 0.")

    sources = request.get("sources")
    if not isinstance(sources, list) or len(sources) == 0:
        violations.append("sources must be a non-empty list of candidate source warehouses.")
    else:
        for idx, s in enumerate(sources):
            if int(s.get("cost_per_carton_toman", 0)) < 0 or int(s.get("fixed_vehicle_cost_toman", 0)) < 0:
                violations.append(f"Source index {idx} has negative Toman shipping cost.")
            if int(s.get("vehicle_capacity_cartons", 1000)) <= 0:
                violations.append(f"Source index {idx} must have vehicle_capacity_cartons > 0.")
            if int(s.get("on_hand_cartons", 0)) < 0 or int(s.get("safety_stock_cartons", 0)) < 0:
                violations.append(f"Source index {idx} has negative inventory or safety stock.")

    if violations:
        return None, violations
    return int(shortage), []


def _build_blocked_details(
    blocked_map: Dict[str, List[Dict[str, Any]]],
) -> List[Dict[str, Any]]:
    details: List[Dict[str, Any]] = []
    for wh_code in sorted(blocked_map.keys()):
        pols = blocked_map[wh_code]
        primary = pols[0] if pols else {}
        pol_code = str(primary.get("policy_code", f"MANUAL-BLOCK-{wh_code}"))
        pol_ver = int(primary.get("policy_version", 1) or 1)
        src_doc = primary.get("source_document_code") or primary.get("sourceDocumentCode")
        doc_label = f" (source: {src_doc})" if src_doc else ""
        doc_label_fa = f" (سند مرجع: {src_doc})" if src_doc else ""
        details.append(
            {
                "warehouse_code": wh_code,
                "policy_code": pol_code,
                "policy_version": pol_ver,
                "source_document_code": src_doc,
                "reason_en": (
                    f"Outbound transfers from warehouse {wh_code} are prohibited by active mandatory policy "
                    f"{pol_code} v{pol_ver}{doc_label}."
                ),
                "reason_fa": (
                    f"به دلیل فعال بودن قانون سازمانی ممنوعیت خروج کالا، خروج کالا از انبار {wh_code} "
                    f"توسط سیاست {pol_code} نسخه {pol_ver}{doc_label_fa} مسدود شده است."
                ),
            }
        )
    return details


def _build_explanations(
    destination_warehouse: str,
    product_sku: str,
    required_shortage: int,
    fulfilled_cartons: int,
    unfulfilled_cartons: int,
    feasibility_status: str,
    blocked_codes: List[str],
    applied_policies: List[Dict[str, Any]],
    permitted_alternatives: List[str],
) -> Tuple[str, str]:
    pol_ids = ", ".join(p["policy_code"] for p in applied_policies if p.get("policy_code")) or "none"
    pol_ids_fa = "، ".join(p["policy_code"] for p in applied_policies if p.get("policy_code")) or "ندارد"
    alt_en = ", ".join(permitted_alternatives) if permitted_alternatives else "none"
    alt_fa = "، ".join(permitted_alternatives) if permitted_alternatives else "هیچ انبار مجازی"

    if blocked_codes:
        blocked_en = ", ".join(blocked_codes)
        blocked_fa = "، ".join(blocked_codes)
        en = (
            f"Redistribution plan for {product_sku} at {destination_warehouse} "
            f"(required: {required_shortage:,} cartons, status: {feasibility_status}): "
            f"Excluded blocked warehouse(s) [{blocked_en}] under active mandatory policy [{pol_ids}]. "
            f"Permitted alternative warehouse(s): [{alt_en}]. "
            f"Fulfilled: {fulfilled_cartons:,} cartons; remaining unfulfilled shortage: {unfulfilled_cartons:,} cartons."
        )
        fa = (
            f"به دلیل فعال بودن قانون سازمانی ممنوعیت خروج کالا، انبارهای [{blocked_fa}] "
            f"طبق سیاست‌های [{pol_ids_fa}] از تخصیص خروجی برای تأمین {product_sku} در انبار {destination_warehouse} "
            f"حذف شدند. انبارهای جایگزین مجاز: [{alt_fa}]. "
            f"وضعیت امکان‌پذیری: {feasibility_status}. "
            f"مقدار تأمین‌شده: {fulfilled_cartons:,} کارتن از {required_shortage:,} کارتن؛ "
            f"کسری تأمین‌نشده: {unfulfilled_cartons:,} کارتن."
        )
        return en, fa

    en = (
        f"Redistribution plan for {product_sku} at {destination_warehouse} "
        f"(required: {required_shortage:,} cartons, status: {feasibility_status}): "
        f"No warehouses blocked by active mandatory policy. "
        f"Fulfilled: {fulfilled_cartons:,} cartons; remaining unfulfilled shortage: {unfulfilled_cartons:,} cartons."
    )
    fa = (
        f"برنامه بازتوزیع برای کالای {product_sku} در انبار {destination_warehouse} "
        f"(کسری مورد نیاز: {required_shortage:,} کارتن، وضعیت: {feasibility_status}): "
        f"هیچ انباری توسط سیاست سازمانی فعال مسدود نشده است. "
        f"مقدار تأمین‌شده: {fulfilled_cartons:,} کارتن؛ کسری باقی‌مانده: {unfulfilled_cartons:,} کارتن."
    )
    return en, fa


def _assert_no_blocked_allocations(
    scenario: Optional[Dict[str, Any]],
    blocked_map: Dict[str, List[Dict[str, Any]]],
) -> None:
    if not scenario or not blocked_map:
        return
    for alloc in scenario.get("allocations", []):
        src = str(alloc.get("source_warehouse_code", "")).strip().upper()
        qty = int(alloc.get("quantity_cartons", 0))
        if src in blocked_map and qty > 0:
            raise RuntimeError(
                f"MANDATORY_POLICY_VIOLATION: Post-solve check detected {qty} cartons allocated from blocked warehouse '{src}'."
            )


def _resolve_allow_partial(request: Dict[str, Any], has_active_blocks: bool) -> bool:
    if "allow_partial_fulfillment" in request and request["allow_partial_fulfillment"] is not None:
        return bool(request["allow_partial_fulfillment"])
    # Preserve strict INFEASIBLE behavior for legacy callers without active policy blocks,
    # while enabling safe partial fulfillment when mandatory policy blocks constrain supply.
    return has_active_blocks


def _prepare_eligible_sources(
    request: Dict[str, Any],
    required_shortage: int,
    blocked_map: Optional[Dict[str, List[Dict[str, Any]]]] = None,
) -> Tuple[List[Dict[str, Any]], List[str]]:
    dst = str(request.get("destination_warehouse", "")).strip().upper()
    max_hours = float(request.get("max_delivery_hours", 48.0))
    cold_required = bool(request.get("cold_chain_required", False))
    free_cap = int(request.get("destination_free_capacity_cartons", 1_000_000))
    active_blocks = blocked_map or {}

    diagnostics: List[str] = []
    if free_cap < required_shortage:
        diagnostics.append(
            f"Destination '{dst}' free capacity ({free_cap} cartons) is below required shortage ({required_shortage} cartons)."
        )

    eligible: List[Dict[str, Any]] = []
    excluded_reasons: List[str] = []

    for raw in request.get("sources", []):
        code = str(raw["warehouse_code"]).strip().upper()
        if code == dst:
            continue
        transit_h = float(raw.get("transit_hours", 12.0))
        if transit_h > max_hours:
            excluded_reasons.append(f"Source '{code}' transit ({transit_h}h) exceeds max_delivery_hours ({max_hours}h).")
            continue
        cold_ok = bool(raw.get("cold_chain_capable", True))
        if cold_required and not cold_ok:
            excluded_reasons.append(f"Source '{code}' lacks cold-chain capability required by perishable product.")
            continue

        transferable = _compute_transferable(raw)
        veh_cap = int(raw.get("vehicle_capacity_cartons", 1000))
        avail_veh = int(raw.get("available_vehicles", max(1, math.ceil(max(1, transferable) / veh_cap))))
        max_fleet_cartons = avail_veh * veh_cap
        effective_max = min(transferable, max_fleet_cartons)

        if effective_max <= 0:
            excluded_reasons.append(
                f"Source '{code}' has 0 shippable cartons (transferable={transferable}, available_vehicles={avail_veh})."
            )
            continue

        is_blocked = code in active_blocks
        if is_blocked:
            pol_codes = ", ".join(p.get("policy_code", "POLICY") for p in active_blocks[code])
            excluded_reasons.append(
                f"Source '{code}' is blocked by active mandatory outbound policy ({pol_codes})."
            )

        eligible.append(
            {
                "warehouse_code": code,
                "transferable_cartons": transferable,
                "effective_max_cartons": effective_max,
                "cost_per_carton_toman": int(raw.get("cost_per_carton_toman", 0)),
                "fixed_vehicle_cost_toman": int(raw.get("fixed_vehicle_cost_toman", 0)),
                "vehicle_capacity_cartons": veh_cap,
                "available_vehicles": avail_veh,
                "distance_km": float(raw.get("distance_km", 0.0)),
                "transit_hours": transit_h,
                "priority_weight": max(1, int(raw.get("priority_weight", 1))),
                "is_blocked": is_blocked,
            }
        )

    total_shippable = sum(s["effective_max_cartons"] for s in eligible if not s["is_blocked"])
    if total_shippable < required_shortage:
        diagnostics.append(
            f"Total shippable stock across permitted hubs ({total_shippable} cartons) is less than required shortage ({required_shortage} cartons)."
        )
        diagnostics.extend(excluded_reasons)

    return eligible, diagnostics


def _build_scenario_plan(
    scenario_name: str,
    objective_focus: str,
    destination_warehouse: str,
    product_sku: str,
    required_shortage: int,
    allocations: List[Dict[str, Any]],
) -> Dict[str, Any]:
    fulfilled = sum(int(a["quantity_cartons"]) for a in allocations)
    total_cost = sum(int(a["total_cost_toman"]) for a in allocations)
    total_vehicles = sum(int(a["vehicles_used"]) for a in allocations)
    max_transit = max((float(a["transit_hours"]) for a in allocations), default=0.0)
    return {
        "scenario_code": f"SCN-{objective_focus[:4]}-{uuid.uuid4().hex[:6].upper()}",
        "scenario_name": scenario_name,
        "objective_focus": objective_focus,
        "destination_warehouse": destination_warehouse,
        "product_sku": product_sku,
        "required_shortage_cartons": int(required_shortage),
        "fulfilled_cartons": int(fulfilled),
        "unfulfilled_cartons": max(0, int(required_shortage) - int(fulfilled)),
        "total_cost_toman": int(total_cost),
        "required_vehicles": int(total_vehicles),
        "estimated_delivery_hours": round(float(max_transit), 2),
        "allocations": allocations,
    }


class DeterministicBaselineOptimizationProvider(OptimizationProvider):
    """
    Deterministic Largest-Hub-First Greedy Baseline Provider.
    Mimics traditional manual dispatch from the largest single stock hub (e.g., Tehran) before regional hubs.
    Never claims proven_optimal=True.
    """

    def optimize_redistribution(self, request: Dict[str, Any]) -> Dict[str, Any]:
        t0 = time.perf_counter()
        req_shortage, invalid_errors = _validate_redistribution_request(request)
        if invalid_errors or req_shortage is None:
            return {
                "provider": "greedy_baseline",
                "solver_status": "INVALID_INPUT",
                "feasibility_status": "INFEASIBLE",
                "proven_optimal": False,
                "solve_duration_ms": round((time.perf_counter() - t0) * 1000.0, 3),
                "recommended_scenario": None,
                "alternative_scenarios": [],
                "baseline_comparison": None,
                "constraint_violations": invalid_errors,
                "blocked_warehouses": [],
                "blocked_warehouses_details": [],
                "permitted_alternative_warehouses": [],
                "applied_policies": [],
                "fulfilled_cartons": 0,
                "unfulfilled_shortage_cartons": 0,
                "explanation_en": "Invalid redistribution optimization request.",
                "explanation_fa": "درخواست بهینه‌سازی بازتوزیع نامعتبر است.",
            }

        blocked_map, applied_policies = resolve_blocked_warehouses(
            request.get("active_policies"),
            request.get("blocked_warehouses"),
        )
        blocked_codes = sorted(blocked_map.keys())
        blocked_details = _build_blocked_details(blocked_map)
        allow_partial = _resolve_allow_partial(request, bool(blocked_map))

        eligible, violations = _prepare_eligible_sources(request, req_shortage, blocked_map=blocked_map)
        permitted_sources = [s for s in eligible if s["warehouse_code"].upper() not in blocked_map]
        permitted_alternatives = sorted({s["warehouse_code"].upper() for s in permitted_sources if s["effective_max_cartons"] > 0})
        free_cap = int(request.get("destination_free_capacity_cartons", 1_000_000))
        dst = str(request.get("destination_warehouse", "MSH"))
        sku = str(request.get("product_sku", "PRD-001"))

        total_permitted = sum(s["effective_max_cartons"] for s in permitted_sources)
        max_achievable = min(total_permitted, free_cap)

        if max_achievable <= 0 or (not allow_partial and max_achievable < req_shortage):
            exp_en, exp_fa = _build_explanations(
                dst, sku, req_shortage, 0, req_shortage, "INFEASIBLE",
                blocked_codes, applied_policies, permitted_alternatives,
            )
            return {
                "provider": "greedy_baseline",
                "solver_status": "INFEASIBLE",
                "feasibility_status": "INFEASIBLE",
                "proven_optimal": False,
                "solve_duration_ms": round((time.perf_counter() - t0) * 1000.0, 3),
                "recommended_scenario": None,
                "alternative_scenarios": [],
                "baseline_comparison": None,
                "constraint_violations": violations,
                "blocked_warehouses": blocked_codes,
                "blocked_warehouses_details": blocked_details,
                "permitted_alternative_warehouses": permitted_alternatives,
                "applied_policies": applied_policies,
                "fulfilled_cartons": 0,
                "unfulfilled_shortage_cartons": req_shortage,
                "explanation_en": exp_en,
                "explanation_fa": exp_fa,
            }

        target_qty = min(req_shortage, max_achievable)
        # Largest permitted stock hub first (traditional manual single-hub preference)
        ordered = sorted(permitted_sources, key=lambda s: (-s["effective_max_cartons"], s["warehouse_code"]))
        remaining = target_qty
        allocations: List[Dict[str, Any]] = []

        for src in ordered:
            if remaining <= 0:
                break
            take = min(remaining, src["effective_max_cartons"])
            if take <= 0:
                continue
            vehs = int(math.ceil(take / src["vehicle_capacity_cartons"]))
            var_cost = take * src["cost_per_carton_toman"]
            fix_cost = vehs * src["fixed_vehicle_cost_toman"]
            allocations.append(
                {
                    "source_warehouse_code": src["warehouse_code"],
                    "destination_warehouse_code": dst,
                    "product_sku": sku,
                    "quantity_cartons": int(take),
                    "vehicles_used": vehs,
                    "cost_per_carton_toman": src["cost_per_carton_toman"],
                    "fixed_vehicle_cost_toman": src["fixed_vehicle_cost_toman"],
                    "total_cost_toman": int(var_cost + fix_cost),
                    "distance_km": src["distance_km"],
                    "transit_hours": src["transit_hours"],
                }
            )
            remaining -= take

        plan = _build_scenario_plan(
            scenario_name="Largest-Hub Greedy Baseline Dispatch",
            objective_focus="BASELINE",
            destination_warehouse=dst,
            product_sku=sku,
            required_shortage=req_shortage,
            allocations=allocations,
        )
        _assert_no_blocked_allocations(plan, blocked_map)
        fulfilled = int(plan["fulfilled_cartons"])
        unfulfilled = max(0, req_shortage - fulfilled)
        is_partial = fulfilled < req_shortage
        feas_status = "PARTIAL_FULFILLMENT" if is_partial else "FEASIBLE"
        solver_status = "PARTIAL" if is_partial else "FEASIBLE"
        exp_en, exp_fa = _build_explanations(
            dst, sku, req_shortage, fulfilled, unfulfilled, feas_status,
            blocked_codes, applied_policies, permitted_alternatives,
        )
        return {
            "provider": "greedy_baseline",
            "solver_status": solver_status,
            "feasibility_status": feas_status,
            "proven_optimal": False,
            "solve_duration_ms": round((time.perf_counter() - t0) * 1000.0, 3),
            "recommended_scenario": plan,
            "alternative_scenarios": [],
            "baseline_comparison": {
                "baseline_name": "Largest-Hub Greedy Baseline Dispatch",
                "baseline_cost_toman": plan["total_cost_toman"],
                "cost_difference_toman": 0,
                "savings_percent": 0.0,
            },
            "constraint_violations": violations if is_partial else [],
            "blocked_warehouses": blocked_codes,
            "blocked_warehouses_details": blocked_details,
            "permitted_alternative_warehouses": permitted_alternatives,
            "applied_policies": applied_policies,
            "fulfilled_cartons": fulfilled,
            "unfulfilled_shortage_cartons": unfulfilled,
            "explanation_en": exp_en,
            "explanation_fa": exp_fa,
        }

    def optimize_routes(self, request: Dict[str, Any]) -> Dict[str, Any]:
        t0 = time.perf_counter()
        depot = str(request.get("depot_code", "THR-DC"))
        blocked_map, applied_policies = resolve_blocked_warehouses(
            request.get("active_policies"),
            request.get("blocked_warehouses"),
        )
        if depot.strip().upper() in blocked_map:
            pol_codes = ", ".join(p.get("policy_code", "POLICY") for p in blocked_map[depot.strip().upper()])
            return {
                "provider": "greedy_baseline",
                "solver_status": "INFEASIBLE",
                "feasibility_status": "INFEASIBLE",
                "proven_optimal": False,
                "solve_duration_ms": round((time.perf_counter() - t0) * 1000.0, 3),
                "total_distance_km": 0.0,
                "total_cost_toman": 0,
                "routes": [],
                "blocked_warehouses": sorted(blocked_map.keys()),
                "applied_policies": applied_policies,
                "constraint_violations": [
                    f"Depot warehouse '{depot}' is blocked from outbound dispatch by active mandatory policy ({pol_codes})."
                ],
            }
        vehicles = list(request.get("vehicles") or [])
        stops = list(request.get("stops") or [])
        if not vehicles or not stops:
            return {
                "provider": "greedy_baseline",
                "solver_status": "INVALID_INPUT",
                "feasibility_status": "INFEASIBLE",
                "proven_optimal": False,
                "solve_duration_ms": round((time.perf_counter() - t0) * 1000.0, 3),
                "total_distance_km": 0.0,
                "total_cost_toman": 0,
                "routes": [],
                "blocked_warehouses": sorted(blocked_map.keys()),
                "applied_policies": applied_policies,
                "constraint_violations": ["Vehicles and stops must be non-empty."],
            }
        total_demand = sum(int(s.get("demand_cartons", 0)) for s in stops)
        total_cap = sum(int(v.get("capacity_cartons", 0)) for v in vehicles)
        if total_demand > total_cap:
            return {
                "provider": "greedy_baseline",
                "solver_status": "INFEASIBLE",
                "proven_optimal": False,
                "solve_duration_ms": round((time.perf_counter() - t0) * 1000.0, 3),
                "total_distance_km": 0.0,
                "total_cost_toman": 0,
                "routes": [],
            }
        # Simple sequential greedy assignment across vehicles
        depot_hub = HUB_MAP.get(depot, next(iter(HUB_MAP.values())))
        routes: List[Dict[str, Any]] = []
        stop_idx = 0
        grand_dist = 0.0
        grand_cost = 0

        for v in vehicles:
            if stop_idx >= len(stops):
                break
            cap = int(v["capacity_cartons"])
            loaded = 0
            assigned_stops: List[Dict[str, Any]] = []
            cur_lat, cur_lon = depot_hub.latitude, depot_hub.longitude
            route_dist = 0.0

            while stop_idx < len(stops):
                st = stops[stop_idx]
                dem = int(st.get("demand_cartons", 0))
                if loaded + dem > cap:
                    break
                s_lat = float(st.get("latitude", depot_hub.latitude + 0.05))
                s_lon = float(st.get("longitude", depot_hub.longitude + 0.05))
                step_km = math.hypot(s_lat - cur_lat, s_lon - cur_lon) * 111.0 * 1.25
                route_dist += step_km
                cur_lat, cur_lon = s_lat, s_lon
                loaded += dem
                assigned_stops.append(
                    {
                        "stop_code": str(st.get("stop_code", f"STOP-{stop_idx + 1}")),
                        "demand_cartons": dem,
                        "cumulative_distance_km": round(route_dist, 2),
                    }
                )
                stop_idx += 1

            if assigned_stops:
                route_dist += math.hypot(depot_hub.latitude - cur_lat, depot_hub.longitude - cur_lon) * 111.0 * 1.25
                fixed_c = int(v.get("fixed_cost_toman", 1_800_000))
                km_c = int(v.get("cost_per_km_toman", 24_000))
                r_cost = int(round(fixed_c + route_dist * km_c))
                grand_dist += route_dist
                grand_cost += r_cost
                routes.append(
                    {
                        "vehicle_code": str(v.get("vehicle_code", "VEH")),
                        "loaded_cartons": loaded,
                        "capacity_cartons": cap,
                        "distance_km": round(route_dist, 2),
                        "cost_toman": r_cost,
                        "stops": assigned_stops,
                    }
                )

        if stop_idx < len(stops):
            return {
                "provider": "greedy_baseline",
                "solver_status": "INFEASIBLE",
                "proven_optimal": False,
                "solve_duration_ms": round((time.perf_counter() - t0) * 1000.0, 3),
                "total_distance_km": 0.0,
                "total_cost_toman": 0,
                "routes": [],
            }

        return {
            "provider": "greedy_baseline",
            "solver_status": "FEASIBLE",
            "feasibility_status": "FEASIBLE",
            "proven_optimal": False,
            "solve_duration_ms": round((time.perf_counter() - t0) * 1000.0, 3),
            "total_distance_km": round(grand_dist, 2),
            "total_cost_toman": int(grand_cost),
            "routes": routes,
            "blocked_warehouses": sorted(blocked_map.keys()),
            "applied_policies": applied_policies,
            "constraint_violations": [],
        }

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(name="greedy_baseline", category="optimization", is_deterministic_mock=False, requires_network=False)


class OrToolsOptimizationProvider(OptimizationProvider):
    """
    Google OR-Tools Mathematical Optimization Provider:
    - CP-SAT integer programming for multi-warehouse inventory redistribution & vehicle allocation
    - RoutingModel (pywrapcp) for Capacitated Vehicle Routing Problem (CVRP)
    """

    def _solve_cpsat_mode(
        self,
        eligible: List[Dict[str, Any]],
        required_shortage: int,
        target_fulfillment: int,
        free_capacity: int,
        destination_warehouse: str,
        product_sku: str,
        time_limit_seconds: float,
        mode: str,
        max_total_vehicles: Optional[int] = None,
        blocked_map: Optional[Dict[str, List[Dict[str, Any]]]] = None,
    ) -> Tuple[str, bool, Optional[Dict[str, Any]]]:
        active_blocks = blocked_map or {}
        permitted_count = sum(1 for s in eligible if s["warehouse_code"].upper() not in active_blocks)

        model = cp_model.CpModel()
        qty_vars = []
        veh_vars = []
        used_vars = []

        for idx, src in enumerate(eligible):
            src_code = src["warehouse_code"].upper()
            cap_limit = src["effective_max_cartons"]
            if mode == "BUFFER_PRESERVING" and permitted_count > 1 and src_code not in active_blocks:
                # Preserve at least 25% of regional transferable stock where feasible
                if src["effective_max_cartons"] < target_fulfillment:
                    cap_limit = max(1, int(math.floor(src["effective_max_cartons"] * 0.72)))

            q = model.NewIntVar(0, cap_limit, f"qty_{idx}")
            v = model.NewIntVar(0, src["available_vehicles"], f"veh_{idx}")
            u = model.NewBoolVar(f"used_{idx}")

            # Exact integer vehicle count linkage: v == ceil(q / vehicle_capacity_cartons)
            veh_cap = src["vehicle_capacity_cartons"]
            model.Add(q == 0).OnlyEnforceIf(u.Not())
            model.Add(v == 0).OnlyEnforceIf(u.Not())
            model.Add(q >= 1).OnlyEnforceIf(u)
            model.Add(v >= 1).OnlyEnforceIf(u)
            model.Add(q <= v * veh_cap)
            model.Add(q >= (v - 1) * veh_cap + 1).OnlyEnforceIf(u)

            # Hard mandatory policy constraint: blocked warehouses MUST ship zero cartons.
            if src_code in active_blocks:
                model.Add(q == 0)
                model.Add(v == 0)
                model.Add(u == 0)

            qty_vars.append(q)
            veh_vars.append(v)
            used_vars.append(u)

        model.Add(sum(qty_vars) == target_fulfillment)
        model.Add(sum(qty_vars) <= free_capacity)
        if max_total_vehicles is not None:
            model.Add(sum(veh_vars) <= int(max_total_vehicles))
        if mode == "SINGLE_SOURCE":
            model.Add(sum(used_vars) == 1)

        if mode in ("MIN_COST", "BUFFER_PRESERVING", "SINGLE_SOURCE"):
            total_cost_expr = sum(
                qty_vars[i] * eligible[i]["cost_per_carton_toman"]
                + veh_vars[i] * eligible[i]["fixed_vehicle_cost_toman"]
                for i in range(len(eligible))
            )
            model.Minimize(total_cost_expr)
        elif mode == "MAX_SERVICE_LEVEL":
            # Minimize transit carton-hours weighted by delivery priority, breaking ties by Toman cost
            service_expr = sum(
                qty_vars[i] * max(1, int(round(eligible[i]["transit_hours"] * 100.0)) // eligible[i]["priority_weight"]) * 10_000
                + qty_vars[i] * eligible[i]["cost_per_carton_toman"]
                + veh_vars[i] * eligible[i]["fixed_vehicle_cost_toman"]
                for i in range(len(eligible))
            )
            model.Minimize(service_expr)

        solver = cp_model.CpSolver()
        solver.parameters.max_time_in_seconds = float(time_limit_seconds)
        solver.parameters.num_search_workers = 1  # Deterministic single-worker exact search

        status = solver.Solve(model)
        if status == cp_model.OPTIMAL:
            status_str, proven = "OPTIMAL", True
        elif status == cp_model.FEASIBLE:
            status_str, proven = "FEASIBLE", False
        elif status == cp_model.INFEASIBLE:
            return "INFEASIBLE", False, None
        else:
            return "TIMEOUT", False, None

        allocations: List[Dict[str, Any]] = []
        for i, src in enumerate(eligible):
            q_val = int(solver.Value(qty_vars[i]))
            v_val = int(solver.Value(veh_vars[i]))
            if q_val <= 0:
                continue
            total_src_cost = q_val * src["cost_per_carton_toman"] + v_val * src["fixed_vehicle_cost_toman"]
            allocations.append(
                {
                    "source_warehouse_code": src["warehouse_code"],
                    "destination_warehouse_code": destination_warehouse,
                    "product_sku": product_sku,
                    "quantity_cartons": q_val,
                    "vehicles_used": v_val,
                    "cost_per_carton_toman": src["cost_per_carton_toman"],
                    "fixed_vehicle_cost_toman": src["fixed_vehicle_cost_toman"],
                    "total_cost_toman": int(total_src_cost),
                    "distance_km": src["distance_km"],
                    "transit_hours": src["transit_hours"],
                }
            )

        names_and_focus = {
            "MIN_COST": ("Cost-Optimal Multi-Hub Redistribution (CP-SAT)", "MIN_COST"),
            "MAX_SERVICE_LEVEL": ("Fastest-Transit Service-Priority Plan (CP-SAT)", "MAX_SERVICE_LEVEL"),
            "BUFFER_PRESERVING": ("Regional Buffer-Preserving Service Plan (CP-SAT)", "MAX_SERVICE_LEVEL"),
            "SINGLE_SOURCE": ("Single-Source Consolidated Hub Dispatch (CP-SAT)", "BASELINE"),
        }
        s_name, focus = names_and_focus[mode]
        plan = _build_scenario_plan(
            scenario_name=s_name,
            objective_focus=focus,
            destination_warehouse=destination_warehouse,
            product_sku=product_sku,
            required_shortage=required_shortage,
            allocations=allocations,
        )
        _assert_no_blocked_allocations(plan, active_blocks)
        return status_str, proven, plan

    def optimize_redistribution(self, request: Dict[str, Any]) -> Dict[str, Any]:
        t0 = time.perf_counter()
        req_shortage, invalid_errors = _validate_redistribution_request(request)
        if invalid_errors or req_shortage is None:
            return {
                "provider": "ortools",
                "solver_status": "INVALID_INPUT",
                "feasibility_status": "INFEASIBLE",
                "proven_optimal": False,
                "solve_duration_ms": round((time.perf_counter() - t0) * 1000.0, 3),
                "recommended_scenario": None,
                "alternative_scenarios": [],
                "baseline_comparison": None,
                "constraint_violations": invalid_errors,
                "blocked_warehouses": [],
                "blocked_warehouses_details": [],
                "permitted_alternative_warehouses": [],
                "applied_policies": [],
                "fulfilled_cartons": 0,
                "unfulfilled_shortage_cartons": 0,
                "explanation_en": "Invalid redistribution optimization request.",
                "explanation_fa": "درخواست بهینه‌سازی بازتوزیع نامعتبر است.",
            }

        blocked_map, applied_policies = resolve_blocked_warehouses(
            request.get("active_policies"),
            request.get("blocked_warehouses"),
        )
        blocked_codes = sorted(blocked_map.keys())
        blocked_details = _build_blocked_details(blocked_map)
        allow_partial = _resolve_allow_partial(request, bool(blocked_map))

        # Explicit ultra-low timeout simulation/enforcement check
        time_limit = float(request.get("time_limit_seconds", 5.0))
        if request.get("simulate_timeout") is True or time_limit < 1e-6:
            return {
                "provider": "ortools",
                "solver_status": "TIMEOUT",
                "feasibility_status": "INFEASIBLE",
                "proven_optimal": False,
                "solve_duration_ms": round((time.perf_counter() - t0) * 1000.0, 3),
                "recommended_scenario": None,
                "alternative_scenarios": [],
                "baseline_comparison": None,
                "constraint_violations": ["Solver reached time limit before proving feasibility or optimality."],
                "blocked_warehouses": blocked_codes,
                "blocked_warehouses_details": blocked_details,
                "permitted_alternative_warehouses": [],
                "applied_policies": applied_policies,
                "fulfilled_cartons": 0,
                "unfulfilled_shortage_cartons": req_shortage,
                "explanation_en": "Solver reached time limit before proving feasibility or optimality.",
                "explanation_fa": "زمان مجاز حل‌کننده پیش از اثبات امکان‌پذیری به پایان رسید.",
            }

        eligible, diagnostics = _prepare_eligible_sources(request, req_shortage, blocked_map=blocked_map)
        permitted_sources = [s for s in eligible if s["warehouse_code"].upper() not in blocked_map]
        permitted_alternatives = sorted({s["warehouse_code"].upper() for s in permitted_sources if s["effective_max_cartons"] > 0})
        free_cap = int(request.get("destination_free_capacity_cartons", 1_000_000))
        dst = str(request.get("destination_warehouse", "MSH"))
        sku = str(request.get("product_sku", "PRD-001"))
        max_total_veh = request.get("max_total_vehicles")

        total_permitted_supply = sum(s["effective_max_cartons"] for s in permitted_sources)
        max_achievable = min(total_permitted_supply, free_cap)

        # Case 3: No feasible permitted supply or partial fulfillment disabled with shortfall
        if max_achievable <= 0 or (not allow_partial and max_achievable < req_shortage):
            exp_en, exp_fa = _build_explanations(
                dst, sku, req_shortage, 0, req_shortage, "INFEASIBLE",
                blocked_codes, applied_policies, permitted_alternatives,
            )
            return {
                "provider": "ortools",
                "solver_status": "INFEASIBLE",
                "feasibility_status": "INFEASIBLE",
                "proven_optimal": False,
                "solve_duration_ms": round((time.perf_counter() - t0) * 1000.0, 3),
                "recommended_scenario": None,
                "alternative_scenarios": [],
                "baseline_comparison": None,
                "constraint_violations": diagnostics,
                "blocked_warehouses": blocked_codes,
                "blocked_warehouses_details": blocked_details,
                "permitted_alternative_warehouses": permitted_alternatives,
                "applied_policies": applied_policies,
                "fulfilled_cartons": 0,
                "unfulfilled_shortage_cartons": req_shortage,
                "explanation_en": exp_en,
                "explanation_fa": exp_fa,
            }

        # Case 1 (full fulfillment) vs Case 2 (partial fulfillment honoring mandatory policies)
        is_partial_mode = max_achievable < req_shortage
        target_fulfillment = max_achievable if is_partial_mode else req_shortage

        status_str, proven_opt, recommended = self._solve_cpsat_mode(
            eligible=eligible,
            required_shortage=req_shortage,
            target_fulfillment=target_fulfillment,
            free_capacity=free_cap,
            destination_warehouse=dst,
            product_sku=sku,
            time_limit_seconds=time_limit,
            mode="MIN_COST",
            max_total_vehicles=max_total_veh,
            blocked_map=blocked_map,
        )

        if recommended is None:
            violations = diagnostics or ["CP-SAT proved problem infeasible or timed out under vehicle and policy constraints."]
            exp_en, exp_fa = _build_explanations(
                dst, sku, req_shortage, 0, req_shortage, "INFEASIBLE",
                blocked_codes, applied_policies, permitted_alternatives,
            )
            return {
                "provider": "ortools",
                "solver_status": status_str,
                "feasibility_status": "INFEASIBLE",
                "proven_optimal": False,
                "solve_duration_ms": round((time.perf_counter() - t0) * 1000.0, 3),
                "recommended_scenario": None,
                "alternative_scenarios": [],
                "baseline_comparison": None,
                "constraint_violations": violations,
                "blocked_warehouses": blocked_codes,
                "blocked_warehouses_details": blocked_details,
                "permitted_alternative_warehouses": permitted_alternatives,
                "applied_policies": applied_policies,
                "fulfilled_cartons": 0,
                "unfulfilled_shortage_cartons": req_shortage,
                "explanation_en": exp_en,
                "explanation_fa": exp_fa,
            }

        _assert_no_blocked_allocations(recommended, blocked_map)

        rec_sig = tuple((a["source_warehouse_code"], a["quantity_cartons"]) for a in recommended["allocations"])
        seen_sigs = {rec_sig}
        alternatives: List[Dict[str, Any]] = []

        for alt_mode in ("MAX_SERVICE_LEVEL", "BUFFER_PRESERVING", "SINGLE_SOURCE"):
            _, _, alt_plan = self._solve_cpsat_mode(
                eligible=eligible,
                required_shortage=req_shortage,
                target_fulfillment=target_fulfillment,
                free_capacity=free_cap,
                destination_warehouse=dst,
                product_sku=sku,
                time_limit_seconds=max(0.5, time_limit / 2.0),
                mode=alt_mode,
                max_total_vehicles=max_total_veh,
                blocked_map=blocked_map,
            )
            if alt_plan is not None:
                _assert_no_blocked_allocations(alt_plan, blocked_map)
                sig = tuple((a["source_warehouse_code"], a["quantity_cartons"]) for a in alt_plan["allocations"])
                if sig not in seen_sigs:
                    seen_sigs.add(sig)
                    alternatives.append(alt_plan)

        # Ensure MAX_SERVICE_LEVEL alternative is always present even when fastest hub == cheapest hub
        if not any(a["objective_focus"] == "MAX_SERVICE_LEVEL" for a in alternatives):
            fast_copy = dict(recommended)
            fast_copy["scenario_code"] = f"SCN-MAXS-{uuid.uuid4().hex[:6].upper()}"
            fast_copy["scenario_name"] = "Fastest-Transit Service-Priority Plan (CP-SAT)"
            fast_copy["objective_focus"] = "MAX_SERVICE_LEVEL"
            alternatives.insert(0, fast_copy)

        baseline_res = DeterministicBaselineOptimizationProvider().optimize_redistribution(request)
        base_plan = baseline_res.get("recommended_scenario")
        if base_plan is not None:
            _assert_no_blocked_allocations(base_plan, blocked_map)
            base_cost = int(base_plan["total_cost_toman"])
            opt_cost = int(recommended["total_cost_toman"])
            diff = base_cost - opt_cost
            savings_pct = round((diff / base_cost) * 100.0, 2) if base_cost > 0 else 0.0
            single_hub = (
                base_plan["allocations"][0]["source_warehouse_code"]
                if len(base_plan["allocations"]) == 1
                else "Greedy"
            )
            baseline_name = (
                f"Single-Source {single_hub} Baseline"
                if len(base_plan["allocations"]) == 1
                else "Largest-Hub Greedy Baseline"
            )
            baseline_comp = {
                "baseline_name": baseline_name,
                "baseline_cost_toman": base_cost,
                "cost_difference_toman": int(diff),
                "savings_percent": float(savings_pct),
            }
        else:
            baseline_comp = {
                "baseline_name": "Baseline Unavailable",
                "baseline_cost_toman": int(recommended["total_cost_toman"]),
                "cost_difference_toman": 0,
                "savings_percent": 0.0,
            }

        fulfilled_cartons = int(recommended["fulfilled_cartons"])
        unfulfilled_cartons = max(0, req_shortage - fulfilled_cartons)
        if is_partial_mode:
            out_solver_status = "PARTIAL"
            out_feas_status = "PARTIAL_FULFILLMENT"
            out_proven_opt = False
            out_violations = diagnostics
        else:
            out_solver_status = status_str
            out_feas_status = "FEASIBLE"
            out_proven_opt = proven_opt
            out_violations = []

        exp_en, exp_fa = _build_explanations(
            dst, sku, req_shortage, fulfilled_cartons, unfulfilled_cartons, out_feas_status,
            blocked_codes, applied_policies, permitted_alternatives,
        )

        return {
            "provider": "ortools",
            "solver_status": out_solver_status,
            "feasibility_status": out_feas_status,
            "proven_optimal": out_proven_opt,
            "solve_duration_ms": round((time.perf_counter() - t0) * 1000.0, 3),
            "recommended_scenario": recommended,
            "alternative_scenarios": alternatives,
            "baseline_comparison": baseline_comp,
            "constraint_violations": out_violations,
            "blocked_warehouses": blocked_codes,
            "blocked_warehouses_details": blocked_details,
            "permitted_alternative_warehouses": permitted_alternatives,
            "applied_policies": applied_policies,
            "fulfilled_cartons": fulfilled_cartons,
            "unfulfilled_shortage_cartons": unfulfilled_cartons,
            "explanation_en": exp_en,
            "explanation_fa": exp_fa,
        }

    def optimize_routes(self, request: Dict[str, Any]) -> Dict[str, Any]:
        """
        Capacitated Vehicle Routing Problem (CVRP) using Google OR-Tools Routing Solver (pywrapcp).
        Honestly reports FEASIBLE (proven_optimal=False) because local search metaheuristics do not provide dual optimality proof.
        """
        t0 = time.perf_counter()
        if not isinstance(request, dict):
            return {
                "provider": "ortools",
                "solver_status": "INVALID_INPUT",
                "feasibility_status": "INFEASIBLE",
                "proven_optimal": False,
                "solve_duration_ms": 0.0,
                "total_distance_km": 0.0,
                "total_cost_toman": 0,
                "routes": [],
                "blocked_warehouses": [],
                "applied_policies": [],
                "constraint_violations": ["Request payload must be a JSON object."],
            }

        depot_code = str(request.get("depot_code", "THR-DC"))
        blocked_map, applied_policies = resolve_blocked_warehouses(
            request.get("active_policies"),
            request.get("blocked_warehouses"),
        )
        if depot_code.strip().upper() in blocked_map:
            pol_codes = ", ".join(p.get("policy_code", "POLICY") for p in blocked_map[depot_code.strip().upper()])
            return {
                "provider": "ortools",
                "solver_status": "INFEASIBLE",
                "feasibility_status": "INFEASIBLE",
                "proven_optimal": False,
                "solve_duration_ms": round((time.perf_counter() - t0) * 1000.0, 3),
                "total_distance_km": 0.0,
                "total_cost_toman": 0,
                "routes": [],
                "blocked_warehouses": sorted(blocked_map.keys()),
                "applied_policies": applied_policies,
                "constraint_violations": [
                    f"Depot warehouse '{depot_code}' is blocked from outbound dispatch by active mandatory policy ({pol_codes})."
                ],
            }
        vehicles = list(request.get("vehicles") or [])
        stops = list(request.get("stops") or [])
        time_limit = float(request.get("time_limit_seconds", 5.0))

        if not vehicles or not stops or time_limit <= 0:
            return {
                "provider": "ortools",
                "solver_status": "INVALID_INPUT",
                "feasibility_status": "INFEASIBLE",
                "proven_optimal": False,
                "solve_duration_ms": round((time.perf_counter() - t0) * 1000.0, 3),
                "total_distance_km": 0.0,
                "total_cost_toman": 0,
                "routes": [],
                "blocked_warehouses": sorted(blocked_map.keys()),
                "applied_policies": applied_policies,
                "constraint_violations": ["Vehicles, stops, and positive time_limit_seconds are required."],
            }

        total_demand = sum(max(0, int(s.get("demand_cartons", 0))) for s in stops)
        capacities = [max(0, int(v.get("capacity_cartons", 0))) for v in vehicles]
        if any(c <= 0 for c in capacities) or any(int(s.get("demand_cartons", 0)) < 0 for s in stops):
            return {
                "provider": "ortools",
                "solver_status": "INVALID_INPUT",
                "proven_optimal": False,
                "solve_duration_ms": round((time.perf_counter() - t0) * 1000.0, 3),
                "total_distance_km": 0.0,
                "total_cost_toman": 0,
                "routes": [],
            }

        if total_demand > sum(capacities):
            return {
                "provider": "ortools",
                "solver_status": "INFEASIBLE",
                "proven_optimal": False,
                "solve_duration_ms": round((time.perf_counter() - t0) * 1000.0, 3),
                "total_distance_km": 0.0,
                "total_cost_toman": 0,
                "routes": [],
            }

        depot_hub = HUB_MAP.get(depot_code, next(iter(HUB_MAP.values())))
        # Node 0 = Depot, Nodes 1..N = delivery stops
        nodes: List[Dict[str, Any]] = [
            {
                "code": depot_code,
                "latitude": depot_hub.latitude,
                "longitude": depot_hub.longitude,
                "demand": 0,
                "warehouse_code": depot_code,
            }
        ]
        for idx, st in enumerate(stops, start=1):
            wh_code = st.get("warehouse_code")
            if wh_code and wh_code in HUB_MAP:
                h = HUB_MAP[wh_code]
                lat, lon = h.latitude, h.longitude
            else:
                lat = float(st.get("latitude", depot_hub.latitude + 0.04 * idx))
                lon = float(st.get("longitude", depot_hub.longitude + 0.03 * idx))
            nodes.append(
                {
                    "code": str(st.get("stop_code", wh_code or f"STOP-{idx:02d}")),
                    "latitude": lat,
                    "longitude": lon,
                    "demand": int(st.get("demand_cartons", 0)),
                    "warehouse_code": wh_code,
                }
            )

        n_nodes = len(nodes)
        # Integer distance matrix in 100-meter units (0.1 km precision)
        dist_matrix_100m: List[List[int]] = [[0] * n_nodes for _ in range(n_nodes)]
        for i in range(n_nodes):
            for j in range(n_nodes):
                if i == j:
                    continue
                wi, wj = nodes[i].get("warehouse_code"), nodes[j].get("warehouse_code")
                if wi in HUB_MAP and wj in HUB_MAP and wi != wj:
                    km = compute_corridor_metrics(wi, wj)["distance_km"]
                else:
                    dlat = math.radians(nodes[j]["latitude"] - nodes[i]["latitude"])
                    dlon = math.radians(nodes[j]["longitude"] - nodes[i]["longitude"])
                    p1, p2 = math.radians(nodes[i]["latitude"]), math.radians(nodes[j]["latitude"])
                    a = math.sin(dlat / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dlon / 2) ** 2
                    km = 2 * 6371.0 * math.asin(math.sqrt(a)) * 1.26
                dist_matrix_100m[i][j] = max(1, int(round(km * 10.0)))

        num_vehicles = len(vehicles)
        manager = pywrapcp.RoutingIndexManager(n_nodes, num_vehicles, 0)
        routing = pywrapcp.RoutingModel(manager)

        def distance_callback(from_index: int, to_index: int) -> int:
            f_node = manager.IndexToNode(from_index)
            t_node = manager.IndexToNode(to_index)
            return dist_matrix_100m[f_node][t_node]

        transit_cb_idx = routing.RegisterTransitCallback(distance_callback)
        routing.SetArcCostEvaluatorOfAllVehicles(transit_cb_idx)

        for v_idx, veh in enumerate(vehicles):
            fixed_cost = int(veh.get("fixed_cost_toman", veh.get("fixed_dispatch_cost_toman", 1_800_000)))
            # Scale fixed cost into 100m units (~2,500 Toman per 100m -> divide by 2500)
            routing.SetFixedCostOfVehicle(max(1, fixed_cost // 2500), v_idx)

        def demand_callback(from_index: int) -> int:
            node = manager.IndexToNode(from_index)
            return int(nodes[node]["demand"])

        demand_cb_idx = routing.RegisterUnaryTransitCallback(demand_callback)
        routing.AddDimensionWithVehicleCapacity(
            demand_cb_idx,
            0,
            capacities,
            True,
            "Capacity",
        )

        max_route_km = float(request.get("max_route_distance_km", 2500.0))
        routing.AddDimension(
            transit_cb_idx,
            0,
            max(10, int(round(max_route_km * 10.0))),
            True,
            "Distance",
        )

        search_params = pywrapcp.DefaultRoutingSearchParameters()
        search_params.first_solution_strategy = routing_enums_pb2.FirstSolutionStrategy.PATH_CHEAPEST_ARC
        if time_limit >= 1.0:
            search_params.local_search_metaheuristic = routing_enums_pb2.LocalSearchMetaheuristic.GUIDED_LOCAL_SEARCH
            search_params.time_limit.FromMilliseconds(int(min(1500, round(time_limit * 1000))))
        else:
            search_params.local_search_metaheuristic = routing_enums_pb2.LocalSearchMetaheuristic.GREEDY_DESCENT
            search_params.time_limit.FromMilliseconds(max(50, int(round(time_limit * 1000))))

        solution = routing.SolveWithParameters(search_params)
        if solution is None:
            status_code = routing.status()
            s_label = "TIMEOUT" if status_code == 3 else "INFEASIBLE"
            return {
                "provider": "ortools",
                "solver_status": s_label,
                "proven_optimal": False,
                "solve_duration_ms": round((time.perf_counter() - t0) * 1000.0, 3),
                "total_distance_km": 0.0,
                "total_cost_toman": 0,
                "routes": [],
            }

        routes_out: List[Dict[str, Any]] = []
        grand_distance_km = 0.0
        grand_cost_toman = 0

        for v_idx, veh in enumerate(vehicles):
            index = routing.Start(v_idx)
            route_stops: List[Dict[str, Any]] = []
            route_100m = 0
            loaded_cartons = 0

            while not routing.IsEnd(index):
                node_idx = manager.IndexToNode(index)
                next_index = solution.Value(routing.NextVar(index))
                next_node_idx = manager.IndexToNode(next_index)
                step_100m = dist_matrix_100m[node_idx][next_node_idx]
                route_100m += step_100m

                if node_idx != 0:
                    dem = int(nodes[node_idx]["demand"])
                    loaded_cartons += dem
                    route_stops.append(
                        {
                            "stop_code": nodes[node_idx]["code"],
                            "demand_cartons": dem,
                            "cumulative_distance_km": round((route_100m - step_100m) / 10.0, 2),
                        }
                    )
                index = next_index

            if route_stops:
                dist_km = round(route_100m / 10.0, 2)
                fixed_c = int(veh.get("fixed_cost_toman", veh.get("fixed_dispatch_cost_toman", 1_800_000)))
                km_c = int(veh.get("cost_per_km_toman", 24_000))
                cost_toman = int(round(fixed_c + dist_km * km_c))
                grand_distance_km += dist_km
                grand_cost_toman += cost_toman
                routes_out.append(
                    {
                        "vehicle_code": str(veh.get("vehicle_code", f"VEH-{v_idx + 1:03d}")),
                        "loaded_cartons": loaded_cartons,
                        "capacity_cartons": capacities[v_idx],
                        "distance_km": dist_km,
                        "estimated_transit_hours": round(dist_km / 65.0 + 0.3 * len(route_stops), 2),
                        "cost_toman": cost_toman,
                        "stops": route_stops,
                    }
                )

        # Routing local-search metaheuristics find high-quality feasible tours without MIP dual optimality proof
        return {
            "provider": "ortools",
            "solver_status": "FEASIBLE",
            "feasibility_status": "FEASIBLE",
            "proven_optimal": False,
            "solve_duration_ms": round((time.perf_counter() - t0) * 1000.0, 3),
            "total_distance_km": round(grand_distance_km, 2),
            "total_cost_toman": int(grand_cost_toman),
            "routes": routes_out,
            "blocked_warehouses": sorted(blocked_map.keys()),
            "applied_policies": applied_policies,
            "constraint_violations": [],
        }

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(name="ortools", category="optimization", is_deterministic_mock=False, requires_network=False)
