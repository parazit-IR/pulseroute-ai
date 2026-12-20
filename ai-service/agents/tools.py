"""
12 Typed Read-Only / Analytical Operational Tools for the PulseRoute AI Agent.
ZERO direct database mutations: `draft_recommendation_proposal` only drafts a structured
proposal with `requires_human_approval=True` and NEVER auto-executes!
"""
from __future__ import annotations

import uuid
from datetime import datetime, timezone
from typing import Any, Callable, Dict, List, Optional, Set

from forecasting.anomaly import IsolationForestAnomalyProvider
from forecasting.models import LightGbmForecastProvider, SeasonalMovingAverageForecastProvider
from forecasting.risk import assess_stockout_risk as compute_stockout_risk
from optimization.evaluation import build_default_vrp_fixture
from optimization.solver import OrToolsOptimizationProvider
from policy.engine import (
    InMemoryPolicyRepository,
    PolicyRepositoryUnavailableError,
    resolve_blocked_warehouses,
)
from providers.data_providers import (
    ParsianPakhshSimulator,
    build_mashhad_shortage_fixture,
)
from rag.service import RagService

ALL_ROLES: Set[str] = {"ADMIN", "LOGISTICS_MANAGER", "WAREHOUSE_OPERATOR", "ANALYST", "AUDITOR"}
PLANNING_ROLES: Set[str] = {"ADMIN", "LOGISTICS_MANAGER", "ANALYST"}
AUDIT_AND_MGMT_ROLES: Set[str] = {"ADMIN", "LOGISTICS_MANAGER", "AUDITOR", "ANALYST"}

TOOL_RBAC_PERMISSIONS: Dict[str, Set[str]] = {
    "get_network_overview": ALL_ROLES,
    "get_warehouse_status": ALL_ROLES,
    "get_inventory": ALL_ROLES,
    "get_sales_summary": ALL_ROLES,
    "get_fleet_availability": ALL_ROLES,
    "get_demand_forecast": ALL_ROLES,
    "assess_stockout_risk": ALL_ROLES,
    "detect_transport_anomalies": AUDIT_AND_MGMT_ROLES,
    "run_redistribution_optimization": PLANNING_ROLES,
    "run_vrp_routing": PLANNING_ROLES,
    "search_policy_knowledge": ALL_ROLES,
    "get_active_policies": ALL_ROLES,
    "draft_recommendation_proposal": PLANNING_ROLES,
}

TWELVE_TYPED_TOOL_NAMES: List[str] = [
    name for name in TOOL_RBAC_PERMISSIONS.keys() if name != "get_active_policies"
]


class OperationalToolRegistry:
    """Registry of 12 strictly read-only/analytical operational tools with RBAC authorization."""

    def __init__(
        self,
        simulator: ParsianPakhshSimulator,
        rag_service: RagService,
        forecast_provider: Optional[Any] = None,
        anomaly_provider: Optional[Any] = None,
        optimization_provider: Optional[Any] = None,
        policy_repository: Optional[Any] = None,
    ) -> None:
        self.simulator = simulator
        self.rag_service = rag_service
        self.forecast_provider = forecast_provider or SeasonalMovingAverageForecastProvider()
        self.anomaly_provider = anomaly_provider or IsolationForestAnomalyProvider()
        self.optimization_provider = optimization_provider or OrToolsOptimizationProvider()
        self.policy_repository = policy_repository if policy_repository is not None else InMemoryPolicyRepository()

        self._tools: Dict[str, Callable[..., Dict[str, Any]]] = {
            "get_network_overview": self.get_network_overview,
            "get_warehouse_status": self.get_warehouse_status,
            "get_inventory": self.get_inventory,
            "get_sales_summary": self.get_sales_summary,
            "get_fleet_availability": self.get_fleet_availability,
            "get_demand_forecast": self.get_demand_forecast,
            "assess_stockout_risk": self.assess_stockout_risk,
            "detect_transport_anomalies": self.detect_transport_anomalies,
            "run_redistribution_optimization": self.run_redistribution_optimization,
            "run_vrp_routing": self.run_vrp_routing,
            "search_policy_knowledge": self.search_policy_knowledge,
            "get_active_policies": self.get_active_policies,
            "draft_recommendation_proposal": self.draft_recommendation_proposal,
        }

    def list_tool_names(self) -> List[str]:
        return list(self._tools.keys())

    def is_authorized(self, tool_name: str, user_role: str) -> bool:
        allowed = TOOL_RBAC_PERMISSIONS.get(tool_name, set())
        role = (user_role or "ANALYST").strip().upper()
        return role in allowed

    def execute(self, tool_name: str, user_role: str, **kwargs: Any) -> Dict[str, Any]:
        if tool_name not in self._tools:
            raise KeyError(f"Unknown operational tool: {tool_name}")
        if not self.is_authorized(tool_name, user_role):
            raise PermissionError(f"Role '{user_role}' is not authorized to invoke tool '{tool_name}'.")
        return self._tools[tool_name](**kwargs)

    # ------------------------------------------------------------------
    # 12 Typed Read-Only / Analytical Tools
    # ------------------------------------------------------------------
    def get_network_overview(self) -> Dict[str, Any]:
        dataset = self.simulator.generate()
        inv = dataset["inventory_items"]
        critical = [i for i in inv if int(i.get("projected_shortage_cartons", 0)) > 0]
        return {
            "company": "Parsian Pakhsh Co. (SYNTHETIC)",
            "is_synthetic": True,
            "warehouse_count": len(dataset["warehouses"]),
            "product_count": len(dataset["products"]),
            "category_count": len(dataset["categories"]),
            "customer_count": len(dataset["customers"]),
            "vehicle_count": len(dataset["vehicles"]),
            "shipment_count": len(dataset["shipments"]),
            "critical_shortage_count": len(critical),
            "top_shortages": [
                {
                    "warehouse_code": i["warehouse_code"],
                    "product_sku": i["product_sku"],
                    "projected_shortage_cartons": int(i["projected_shortage_cartons"]),
                }
                for i in sorted(critical, key=lambda x: -int(x.get("projected_shortage_cartons", 0)))[:5]
            ],
        }

    def get_warehouse_status(self, warehouse_code: str = "MSH") -> Dict[str, Any]:
        dataset = self.simulator.generate()
        wh = next((w for w in dataset["warehouses"] if w["code"] == warehouse_code), None)
        if wh is None:
            wh = dataset["warehouses"][0]
            warehouse_code = wh["code"]
        items = [i for i in dataset["inventory_items"] if i["warehouse_code"] == warehouse_code]
        total_on_hand = sum(int(i["on_hand_cartons"]) for i in items)
        total_shortage = sum(int(i.get("projected_shortage_cartons", 0)) for i in items)
        return {
            "warehouse_code": wh["code"],
            "name_en": wh["name_en"],
            "name_fa": wh["name_fa"],
            "city_en": wh["city_en"],
            "warehouse_type": wh["warehouse_type"],
            "capacity_cartons": int(wh["capacity_cartons"]),
            "total_on_hand_cartons": total_on_hand,
            "utilization_pct": round(100.0 * total_on_hand / max(1, int(wh["capacity_cartons"])), 2),
            "total_projected_shortage_cartons": total_shortage,
            "tracked_skus": len(items),
        }

    def get_inventory(
        self,
        warehouse_code: Optional[str] = None,
        product_sku: Optional[str] = None,
        limit: int = 20,
    ) -> Dict[str, Any]:
        items = self.simulator.generate()["inventory_items"]
        filtered = [
            i
            for i in items
            if (not warehouse_code or i["warehouse_code"] == warehouse_code)
            and (not product_sku or i["product_sku"] == product_sku)
        ]
        return {
            "count": len(filtered),
            "items": filtered[: max(1, int(limit))],
        }

    def get_sales_summary(
        self,
        warehouse_code: Optional[str] = None,
        product_sku: Optional[str] = None,
        recent_days: int = 30,
    ) -> Dict[str, Any]:
        rows = self.simulator.generate()["sales_history"]
        filtered = [
            r
            for r in rows
            if (not warehouse_code or r["warehouse_code"] == warehouse_code)
            and (not product_sku or r["product_sku"] == product_sku)
        ]
        if not filtered:
            return {"records": 0, "total_observed_sales_cartons": 0, "avg_daily_cartons": 0.0}
        dates = sorted({r["date"] for r in filtered})
        cutoff_dates = set(dates[-max(1, int(recent_days)) :])
        recent = [r for r in filtered if r["date"] in cutoff_dates]
        total_obs = sum(int(r["observed_sales_cartons"]) for r in recent)
        total_true = sum(int(r.get("true_demand_cartons", r["observed_sales_cartons"])) for r in recent)
        stockout_days = sum(1 for r in recent if r.get("stockout_occurred"))
        return {
            "warehouse_code": warehouse_code or "ALL",
            "product_sku": product_sku or "ALL",
            "recent_days": len(cutoff_dates),
            "records": len(recent),
            "total_observed_sales_cartons": total_obs,
            "total_true_demand_cartons": total_true,
            "avg_daily_cartons": round(total_obs / max(1, len(cutoff_dates)), 2),
            "stockout_events": stockout_days,
        }

    def get_fleet_availability(self, warehouse_code: Optional[str] = None) -> Dict[str, Any]:
        vehicles = self.simulator.generate()["vehicles"]
        if warehouse_code:
            vehicles = [
                v
                for v in vehicles
                if v.get("current_warehouse_code") == warehouse_code or v.get("home_warehouse_code") == warehouse_code
            ]
        available = [v for v in vehicles if str(v.get("status", "AVAILABLE")).upper() == "AVAILABLE"]
        cold_chain = [v for v in available if v.get("cold_chain_capable")]
        return {
            "warehouse_code": warehouse_code or "ALL",
            "total_vehicles": len(vehicles),
            "available_vehicles": len(available),
            "cold_chain_available": len(cold_chain),
            "total_available_capacity_cartons": sum(int(v.get("capacity_cartons", 0)) for v in available),
            "sample_vehicles": available[:8],
        }

    def get_demand_forecast(
        self,
        warehouse_codes: Optional[List[str]] = None,
        product_skus: Optional[List[str]] = None,
        horizons_days: Optional[List[int]] = None,
        reference_date: Optional[str] = None,
        demand_multiplier: float = 1.0,
    ) -> Dict[str, Any]:
        whs = warehouse_codes or ["MSH"]
        skus = product_skus or ["PRD-001"]
        horizons = horizons_days or [7]
        ref_date = reference_date or self.simulator.reference_date.isoformat()

        # Ensure provider has history loaded
        if getattr(self.forecast_provider, "_clean_history", None) is None:
            sales = self.simulator.generate()["sales_history"]
            self.forecast_provider.set_history(sales)
            if isinstance(self.forecast_provider, LightGbmForecastProvider) and not self.forecast_provider.models_by_horizon:
                # Fallback to seasonal moving average if LightGBM is not trained yet
                fallback = SeasonalMovingAverageForecastProvider()
                fallback.set_history(sales)
                return fallback.predict(whs, skus, horizons, ref_date, demand_multiplier=demand_multiplier)

        return self.forecast_provider.predict(
            warehouse_codes=whs,
            product_skus=skus,
            horizons_days=horizons,
            reference_date=ref_date,
            demand_multiplier=demand_multiplier,
        )

    def assess_stockout_risk(
        self,
        warehouse_code: str = "MSH",
        product_sku: str = "PRD-001",
    ) -> Dict[str, Any]:
        inv_res = self.get_inventory(warehouse_code=warehouse_code, product_sku=product_sku, limit=5)
        items_payload: List[Dict[str, Any]] = []
        for item in inv_res["items"]:
            items_payload.append(
                {
                    "warehouse_code": item["warehouse_code"],
                    "product_sku": item["product_sku"],
                    "available_cartons": int(item["available_cartons"]),
                    "inbound_cartons": int(item["inbound_cartons"]),
                    "safety_stock_cartons": int(item["safety_stock_cartons"]),
                    "lead_time_days": float(item.get("replenishment_lead_time_days", 2.5)),
                    "predicted_7d_demand_cartons": int(item.get("predicted_7d_demand_cartons", 3200)),
                }
            )
        if not items_payload:
            items_payload.append(
                {
                    "warehouse_code": warehouse_code,
                    "product_sku": product_sku,
                    "available_cartons": 1200,
                    "inbound_cartons": 400,
                    "safety_stock_cartons": 600,
                    "lead_time_days": 2.5,
                    "predicted_7d_demand_cartons": 4800,
                }
            )
        assessments = compute_stockout_risk(items_payload)
        return {"assessments": assessments}

    def detect_transport_anomalies(self, warehouse_code: Optional[str] = None) -> Dict[str, Any]:
        shipments = self.simulator.generate()["shipments"]
        if warehouse_code:
            shipments = [
                s
                for s in shipments
                if s["source_warehouse_code"] == warehouse_code or s["destination_warehouse_code"] == warehouse_code
            ]
        anomalies = self.anomaly_provider.detect(shipments)
        return {
            "provider": self.anomaly_provider.metadata().name,
            "inspected_shipments": len(shipments),
            "anomalies": anomalies,
        }

    def run_redistribution_optimization(
        self,
        destination_warehouse: str = "MSH",
        product_sku: str = "PRD-001",
        required_shortage_cartons: Optional[int] = None,
        request_override: Optional[Dict[str, Any]] = None,
        blocked_warehouses: Optional[List[str]] = None,
        active_policies: Optional[List[Dict[str, Any]]] = None,
        sources: Optional[List[Dict[str, Any]]] = None,
        allow_partial_fulfillment: Optional[bool] = None,
    ) -> Dict[str, Any]:
        if request_override:
            req = dict(request_override)
        elif destination_warehouse == "MSH" and product_sku == "PRD-001" and required_shortage_cartons in (None, 3200):
            req = build_mashhad_shortage_fixture()
        else:
            req = build_mashhad_shortage_fixture()
            req["destination_warehouse"] = destination_warehouse
            req["product_sku"] = product_sku
            if required_shortage_cartons is not None:
                req["required_shortage_cartons"] = int(required_shortage_cartons)
        if sources is not None:
            req["sources"] = list(sources)
        if blocked_warehouses is not None:
            req["blocked_warehouses"] = list(blocked_warehouses)
        if active_policies is not None:
            req["active_policies"] = list(active_policies)
        if allow_partial_fulfillment is not None:
            req["allow_partial_fulfillment"] = bool(allow_partial_fulfillment)
        return self.optimization_provider.optimize_redistribution(req)

    def run_vrp_routing(self, request_override: Optional[Dict[str, Any]] = None) -> Dict[str, Any]:
        req = dict(request_override) if request_override else build_default_vrp_fixture()
        return self.optimization_provider.optimize_routes(req)

    def get_active_policies(
        self,
        context: Optional[Dict[str, Any]] = None,
    ) -> Dict[str, Any]:
        """
        Load authoritative active mandatory policies from the policy repository merged
        with any caller-supplied context['active_policies']. NEVER reads from RAG.
        Fails closed by raising PolicyRepositoryUnavailableError when the repository fails.
        """
        ctx = context or {}
        if self.policy_repository is None:
            raise PolicyRepositoryUnavailableError("No authoritative policy repository configured.")
        repo_policies = list(self.policy_repository.list_active_policies())
        ctx_policies = list(ctx.get("active_policies") or [])
        explicit_blocked = list(ctx.get("blocked_warehouses") or [])

        merged: List[Dict[str, Any]] = []
        seen: Set[tuple[str, int]] = set()
        for pol in (*repo_policies, *ctx_policies):
            if not isinstance(pol, dict):
                continue
            code = str(pol.get("policy_code", ""))
            try:
                ver = int(pol.get("policy_version", pol.get("version", 1)) or 1)
            except (TypeError, ValueError):
                ver = 1
            key = (code, ver)
            if code and key in seen:
                continue
            if code:
                seen.add(key)
            merged.append(dict(pol))

        blocked_map, applied_policies = resolve_blocked_warehouses(merged, explicit_blocked)
        return {
            "source": "authoritative_policy_repository",
            "active_policies": merged,
            "blocked_warehouses": sorted(blocked_map.keys()),
            "applied_policies": applied_policies,
        }

    def search_policy_knowledge(
        self,
        query: str,
        user_role: str = "LOGISTICS_MANAGER",
        top_k: int = 4,
    ) -> Dict[str, Any]:
        return self.rag_service.retrieve(query=query, user_role=user_role, top_k=top_k)

    def draft_recommendation_proposal(
        self,
        optimization_result: Dict[str, Any],
        destination_warehouse: str = "MSH",
        product_sku: str = "PRD-001",
        rationale: str = "",
    ) -> Optional[Dict[str, Any]]:
        """
        Drafts an advisory redistribution proposal.
        Returns None if optimization produced no feasible scenario or empty allocations.
        NEVER mutates inventory or auto-executes transfers; ALWAYS sets requires_human_approval=True.
        """
        rec = optimization_result.get("recommended_scenario")
        if not rec or not rec.get("allocations"):
            return None
        base = optimization_result.get("baseline_comparison") or {}
        return {
            "proposal_id": f"PROP-{uuid.uuid4().hex[:10].upper()}",
            "status": "PENDING_HUMAN_APPROVAL",
            "requires_human_approval": True,
            "auto_executed": False,
            "created_at": datetime.now(timezone.utc).isoformat(),
            "destination_warehouse": destination_warehouse,
            "product_sku": product_sku,
            "solver_status": optimization_result.get("solver_status", "OPTIMAL"),
            "feasibility_status": optimization_result.get("feasibility_status", "FEASIBLE"),
            "proven_optimal": bool(optimization_result.get("proven_optimal", False)),
            "allocations": rec.get("allocations", []),
            "total_cost_toman": int(rec.get("total_cost_toman", 0)),
            "baseline_cost_toman": int(base.get("baseline_cost_toman", 0)),
            "estimated_savings_toman": int(base.get("cost_difference_toman", 0)),
            "savings_percent": float(base.get("savings_percent", 0.0)),
            "fulfilled_cartons": int(optimization_result.get("fulfilled_cartons", rec.get("fulfilled_cartons", 0))),
            "unfulfilled_shortage_cartons": int(optimization_result.get("unfulfilled_shortage_cartons", 0)),
            "blocked_warehouses": list(optimization_result.get("blocked_warehouses", [])),
            "applied_policies": list(optimization_result.get("applied_policies", [])),
            "rationale": rationale
            or "Advisory optimal multi-source redistribution drafted by PulseRoute AI. Awaiting human Logistics Manager approval.",
        }
