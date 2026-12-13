"""
CLI Entrypoint for Training and Chronological Backtesting Evaluation:
  PYTHONPATH=.:ai-service ai-service/.venv/bin/python -m forecasting.cli --action train|evaluate
Writes canonical evaluation report to reports/forecast_evaluation.json.
"""
from __future__ import annotations

import argparse
import json
from pathlib import Path
from typing import Any, Dict

from providers.data_providers import ParsianPakhshSimulator

from .anomaly import IsolationForestAnomalyProvider
from .models import LightGbmForecastProvider, SeasonalMovingAverageForecastProvider
from .risk import assess_stockout_risk

REPO_ROOT = Path(__file__).resolve().parents[2]
FORECAST_REPORT_PATH = REPO_ROOT / "reports" / "forecast_evaluation.json"


def run_forecast_pipeline(action: str = "evaluate", profile: str = "default", seed: int = 42) -> Dict[str, Any]:
    sim = ParsianPakhshSimulator(profile=profile, seed=seed)
    dataset = sim.generate()
    sales_records = dataset["sales_history"]

    lgbm_provider = LightGbmForecastProvider()
    eval_report = lgbm_provider.train_and_evaluate(sales_records=sales_records, seed=seed)

    sample_pred = lgbm_provider.predict(
        warehouse_codes=["MSH", "SMN", "THR"],
        product_skus=["PRD-001"],
        horizons_days=[1, 7, 30],
        reference_date=dataset["metadata"]["reference_date"],
    )

    msh_risk = assess_stockout_risk(
        [
            {
                "warehouse_code": "MSH",
                "product_sku": "PRD-001",
                "available_cartons": 1800,
                "inbound_cartons": 0,
                "safety_stock_cartons": 600,
                "lead_time_days": 2.5,
                "predicted_7d_demand_cartons": 5000,
            }
        ]
    )[0]

    anomaly_provider = IsolationForestAnomalyProvider(seed=seed)
    detected_anomalies = anomaly_provider.detect(dataset["shipments"])

    full_report = {
        "action": action,
        "is_synthetic": True,
        "dataset_profile": profile,
        "seed": seed,
        "sales_history_rows": len(sales_records),
        **eval_report,
        "sample_predictions": sample_pred["predictions"],
        "mashhad_stockout_risk_check": msh_risk,
        "anomaly_detection_summary": {
            "provider": anomaly_provider.metadata().name,
            "total_shipments_checked": len(dataset["shipments"]),
            "anomalies_detected": len(detected_anomalies),
            "top_anomalies": detected_anomalies[:5],
        },
    }

    FORECAST_REPORT_PATH.parent.mkdir(parents=True, exist_ok=True)
    FORECAST_REPORT_PATH.write_text(json.dumps(full_report, indent=2), encoding="utf-8")
    return full_report


def main() -> None:
    parser = argparse.ArgumentParser(description="PulseRoute AI Demand Forecasting Trainer & Evaluator")
    parser.add_argument("--action", choices=["train", "evaluate"], default="evaluate")
    parser.add_argument("--profile", choices=["default", "ci"], default="default")
    parser.add_argument("--seed", type=int, default=42)
    args = parser.parse_args()

    report = run_forecast_pipeline(action=args.action, profile=args.profile, seed=args.seed)
    print(
        json.dumps(
            {
                "action": args.action,
                "model_version": report["model_version"],
                "metrics": report["metrics"],
                "baseline_metrics": report["baseline_metrics"],
                "outperforms_baseline": report["outperforms_baseline"],
                "report_path": str(FORECAST_REPORT_PATH),
            },
            indent=2,
        )
    )


if __name__ == "__main__":
    main()
