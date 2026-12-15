"""Tests for LightGBM Demand Forecasting, Chronological Splits, Stockout Risk, Anomaly Detection & Persistence."""
from __future__ import annotations

import pandas as pd

from forecasting.anomaly import IsolationForestAnomalyProvider, StatisticalZScoreAnomalyProvider
from forecasting.models import (
    LightGbmForecastProvider,
    SeasonalMovingAverageForecastProvider,
    _chronological_horizon_masks,
)
from forecasting.risk import assess_stockout_risk
from providers.data_providers import ParsianPakhshSimulator


def test_chronological_split_has_zero_temporal_leakage():
    dates = pd.date_range("2025-12-01", periods=365, freq="D")
    series = pd.Series(dates)
    unique_dates = list(dates)

    for horizon in (1, 7, 30):
        train_m, val_m, test_m = _chronological_horizon_masks(series, unique_dates, horizon)
        train_dates = series[train_m]
        val_dates = series[val_m]
        test_dates = series[test_m]

        assert len(train_dates) > 0
        assert len(val_dates) > 0
        assert len(test_dates) > 0

        # Target interval [d, d + H - 1] must never overlap across Train, Val, and Test!
        train_target_end = train_dates.max() + pd.Timedelta(days=horizon - 1)
        val_target_end = val_dates.max() + pd.Timedelta(days=horizon - 1)
        assert train_target_end < val_dates.min()
        assert val_target_end < test_dates.min()


def test_lightgbm_train_evaluate_horizons_and_persistence(tmp_path):
    sim = ParsianPakhshSimulator(seed=42, profile="ci")
    sales = sim.generate()["sales_history"]

    provider = LightGbmForecastProvider(artifacts_dir=tmp_path)
    report = provider.train_and_evaluate(sales, seed=42)

    assert report["provider"] == "lightgbm"
    assert report["train_rows"] > 0
    assert report["test_rows"] > 0
    assert report["metrics"]["mae"] >= 0
    assert report["metrics"]["rmse"] >= 0
    assert report["metrics"]["wape"] >= 0
    assert report["baseline_metrics"]["wape"] >= 0
    assert report["outperforms_baseline"] is True
    assert len(report["warehouse_errors"]) > 0
    assert len(report["product_errors"]) > 0

    # Verify 24h / 7d / 30d predictions
    preds = provider.predict(
        warehouse_codes=["MSH", "SMN"],
        product_skus=["PRD-001"],
        horizons_days=[1, 7, 30],
        reference_date="2026-12-12",
        demand_multiplier=1.0,
    )
    assert len(preds["predictions"]) == 6
    labels = {p["horizon_label"] for p in preds["predictions"]}
    assert labels == {"24h", "7d", "30d"}
    for p in preds["predictions"]:
        assert p["lower_bound_cartons"] <= p["predicted_demand_cartons"] <= p["upper_bound_cartons"]
        assert p["confidence_level"] == 0.9

    # Verify joblib persistence reload into fresh instance
    reloaded = LightGbmForecastProvider(artifacts_dir=tmp_path)
    assert reloaded.model_version == provider.model_version
    assert set(reloaded.models_by_horizon.keys()) == {1, 7, 30}
    reloaded.set_history(sales)
    reloaded_preds = reloaded.predict(["MSH"], ["PRD-001"], [7], "2026-12-12")
    assert len(reloaded_preds["predictions"]) == 1


def test_seasonal_baseline_provider():
    sim = ParsianPakhshSimulator(seed=42, profile="ci")
    sales = sim.generate()["sales_history"]
    baseline = SeasonalMovingAverageForecastProvider()
    rep = baseline.train_and_evaluate(sales, seed=42)
    assert rep["provider"] == "seasonal_baseline"
    assert rep["metrics"]["wape"] > 0
    preds = baseline.predict(["MSH"], ["PRD-001"], [1, 7, 30], "2026-12-12")
    assert len(preds["predictions"]) == 3


def test_stockout_risk_assessment():
    assessments = assess_stockout_risk(
        [
            {
                "warehouse_code": "MSH",
                "product_sku": "PRD-001",
                "available_cartons": 800,
                "inbound_cartons": 200,
                "safety_stock_cartons": 500,
                "lead_time_days": 2.5,
                "predicted_7d_demand_cartons": 4200,
            },
            {
                "warehouse_code": "THR-DC",
                "product_sku": "PRD-001",
                "available_cartons": 15000,
                "inbound_cartons": 2000,
                "safety_stock_cartons": 1500,
                "lead_time_days": 1.5,
                "predicted_7d_demand_cartons": 2100,
            },
        ]
    )
    assert len(assessments) == 2
    msh, thr = assessments[0], assessments[1]
    assert msh["risk_level"] == "CRITICAL"
    assert msh["projected_shortage_cartons"] == 3200
    assert msh["will_stockout_within_lead_time"] is True
    assert thr["risk_level"] == "LOW"
    assert thr["projected_shortage_cartons"] == 0


def test_transport_anomaly_detection_providers():
    sim = ParsianPakhshSimulator(seed=42, profile="ci")
    shipments = sim.generate()["shipments"]

    iso = IsolationForestAnomalyProvider(contamination=0.08, seed=42)
    zscore = StatisticalZScoreAnomalyProvider()

    iso_anoms = iso.detect(shipments)
    z_anoms = zscore.detect(shipments)

    assert len(iso_anoms) > 0
    assert len(z_anoms) > 0
    assert iso_anoms[0]["anomaly_type"] in (
        "TRANSPORT_COST_SPIKE",
        "TRANSIT_DELAY",
        "COMBINED_COST_AND_DELAY",
    )
    assert iso_anoms[0]["severity"] in ("HIGH", "CRITICAL")
