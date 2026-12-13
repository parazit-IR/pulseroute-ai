"""
Transport Cost & Delay Anomaly Detection Providers:
- IsolationForestAnomalyProvider (scikit-learn IsolationForest)
- StatisticalZScoreAnomalyProvider (Robust Median/MAD Z-score baseline)
"""
from __future__ import annotations

from typing import Any, Dict, List

import numpy as np
from sklearn.ensemble import IsolationForest

from providers.ports import AnomalyDetectionProvider, ProviderMetadata


def _extract_anomaly_features(shipment_records: List[Dict[str, Any]]) -> np.ndarray:
    rows = []
    for r in shipment_records:
        dist = max(1.0, float(r.get("distance_km", 100.0)))
        qty = max(1.0, float(r.get("quantity_cartons", 100.0)))
        planned_h = max(0.5, float(r.get("planned_transit_hours", 2.0)))
        delay_h = max(0.0, float(r.get("delay_hours", 0.0)))
        total_cost = max(0.0, float(r.get("transport_cost_toman", 0.0)))
        cpc = float(r.get("cost_per_carton_toman", total_cost / qty))
        cpc_per_100km = cpc / (dist / 100.0)
        delay_ratio = delay_h / planned_h
        rows.append([cpc, cpc_per_100km, delay_h, delay_ratio])
    return np.asarray(rows, dtype=float)


def _classify_anomaly_reason(
    rec: Dict[str, Any],
    feat: np.ndarray,
    med: np.ndarray,
    mad: np.ndarray,
    score: float,
) -> Dict[str, Any]:
    z_cpc_km = (feat[1] - med[1]) / max(mad[1], 1e-6)
    z_delay = (feat[2] - med[2]) / max(mad[2], 1e-6)

    cost_spike = z_cpc_km > 2.4 or feat[0] > med[0] * 1.9
    delay_spike = z_delay > 2.4 or feat[2] >= 4.0

    if cost_spike and delay_spike:
        anom_type = "COMBINED_COST_AND_DELAY"
    elif cost_spike:
        anom_type = "TRANSPORT_COST_SPIKE"
    else:
        anom_type = "TRANSIT_DELAY"

    severity = "CRITICAL" if score >= 0.78 or feat[2] >= 7.0 else "HIGH"
    src = rec.get("source_warehouse_code", "UNKNOWN")
    dst = rec.get("destination_warehouse_code", "UNKNOWN")
    cpc = int(round(feat[0]))
    delay_h = round(float(feat[2]), 1)

    return {
        "shipment_code": str(rec.get("shipment_code", "SHP-UNKNOWN")),
        "source_warehouse_code": str(src),
        "destination_warehouse_code": str(dst),
        "product_sku": str(rec.get("product_sku", "PRD-001")),
        "anomaly_type": anom_type,
        "severity": severity,
        "anomaly_score": round(float(score), 4),
        "cost_per_carton_toman": cpc,
        "delay_hours": delay_h,
        "explanation": (
            f"Corridor {src}->{dst} exhibited {anom_type}: "
            f"{cpc:,} Toman/carton and {delay_h}h transit delay."
        ),
    }


class IsolationForestAnomalyProvider(AnomalyDetectionProvider):
    """Genuine scikit-learn IsolationForest transport cost & delay anomaly detector."""

    def __init__(self, contamination: float = 0.08, seed: int = 42) -> None:
        self.contamination = contamination
        self.seed = seed

    def detect(self, shipment_records: List[Dict[str, Any]]) -> List[Dict[str, Any]]:
        if not shipment_records:
            return []
        if len(shipment_records) < 5:
            return StatisticalZScoreAnomalyProvider().detect(shipment_records)

        x = _extract_anomaly_features(shipment_records)
        med = np.median(x, axis=0)
        mad = np.median(np.abs(x - med), axis=0) * 1.4826 + 1e-6
        x_scaled = (x - med) / mad

        model = IsolationForest(
            n_estimators=120,
            contamination=min(0.25, max(0.02, self.contamination)),
            random_state=self.seed,
        )
        preds = model.fit_predict(x_scaled)
        raw_scores = -model.score_samples(x_scaled)
        min_s, max_s = float(np.min(raw_scores)), float(np.max(raw_scores))
        norm_scores = (raw_scores - min_s) / max(max_s - min_s, 1e-6)

        anomalies: List[Dict[str, Any]] = []
        for idx, rec in enumerate(shipment_records):
            if preds[idx] == -1:
                anomalies.append(_classify_anomaly_reason(rec, x[idx], med, mad, float(norm_scores[idx])))

        anomalies.sort(key=lambda a: a["anomaly_score"], reverse=True)
        return anomalies

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(name="isolation_forest", category="anomaly", is_deterministic_mock=False, requires_network=False)


class StatisticalZScoreAnomalyProvider(AnomalyDetectionProvider):
    """Robust Median/MAD Z-score baseline anomaly detector."""

    def __init__(self, z_threshold: float = 2.8) -> None:
        self.z_threshold = z_threshold

    def detect(self, shipment_records: List[Dict[str, Any]]) -> List[Dict[str, Any]]:
        if not shipment_records:
            return []
        x = _extract_anomaly_features(shipment_records)
        med = np.median(x, axis=0)
        mad = np.median(np.abs(x - med), axis=0) * 1.4826 + 1e-6
        z_scores = np.max(np.abs((x - med) / mad), axis=1)

        anomalies: List[Dict[str, Any]] = []
        for idx, rec in enumerate(shipment_records):
            if z_scores[idx] >= self.z_threshold:
                score = min(0.99, float(z_scores[idx]) / (self.z_threshold * 2.2))
                anomalies.append(_classify_anomaly_reason(rec, x[idx], med, mad, score))

        anomalies.sort(key=lambda a: a["anomaly_score"], reverse=True)
        return anomalies

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(name="zscore_baseline", category="anomaly", is_deterministic_mock=False, requires_network=False)
