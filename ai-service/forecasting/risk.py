"""Stockout Risk Estimator combining forecast demand, available + inbound stock, safety stock, and lead time."""
from __future__ import annotations

from typing import Any, Dict, List


def assess_stockout_risk(items: List[Dict[str, Any]]) -> List[Dict[str, Any]]:
    assessments: List[Dict[str, Any]] = []
    for item in items:
        wh = str(item["warehouse_code"])
        sku = str(item["product_sku"])
        available = max(0, int(item.get("available_cartons", 0)))
        inbound = max(0, int(item.get("inbound_cartons", 0)))
        safety_stock = max(0, int(item.get("safety_stock_cartons", 0)))
        lead_time_days = max(0.1, float(item.get("lead_time_days", 2.0)))
        pred_7d = max(0, int(item.get("predicted_7d_demand_cartons", 0)))

        effective_supply = available + inbound
        projected_shortage = max(0, pred_7d - effective_supply)

        if pred_7d <= 0:
            days_of_cover = 99.0 if effective_supply > 0 else 0.0
        else:
            daily_rate = pred_7d / 7.0
            days_of_cover = round(effective_supply / daily_rate, 2)

        will_stockout_within_lead_time = bool(pred_7d > 0 and days_of_cover < lead_time_days)

        # Calibrated risk score in [0.0, 1.0]
        if pred_7d == 0 and effective_supply >= safety_stock:
            risk_score = 0.05
        else:
            denom = max(1, pred_7d + safety_stock)
            deficit_vs_target = max(0, (pred_7d + safety_stock) - effective_supply)
            shortage_ratio = projected_shortage / max(1, pred_7d)
            buffer_deficit_ratio = deficit_vs_target / denom
            lead_penalty = 0.25 if will_stockout_within_lead_time else 0.0
            risk_score = min(0.99, round(0.50 * shortage_ratio + 0.35 * buffer_deficit_ratio + lead_penalty, 4))

        if (will_stockout_within_lead_time and projected_shortage > 0) or risk_score >= 0.72:
            risk_level = "CRITICAL"
        elif projected_shortage > 0 or risk_score >= 0.48:
            risk_level = "HIGH"
        elif risk_score >= 0.22 or effective_supply < safety_stock:
            risk_level = "MEDIUM"
        else:
            risk_level = "LOW"

        assessments.append(
            {
                "warehouse_code": wh,
                "product_sku": sku,
                "projected_shortage_cartons": int(projected_shortage),
                "days_of_cover": float(days_of_cover),
                "risk_score": float(risk_score),
                "risk_level": risk_level,
                "will_stockout_within_lead_time": will_stockout_within_lead_time,
            }
        )
    return assessments
