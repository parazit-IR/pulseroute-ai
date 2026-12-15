# PulseRoute AI — Demand Forecasting Evaluation Report

> Measured on deterministic synthetic Iranian FMCG sales history (`seed=42`, `153,300` rows across 13 hubs and 100 SKUs, >=365 days) and stored in [forecast_evaluation.json](file:///home/jalalkamali/projects/pulseroute-ai/reports/forecast_evaluation.json).

## 1. Model & Split Methodology
- **Active Provider**: `lightgbm` (`model_version: lgbm-v1.0.1`)
- **Baseline Provider**: `seasonal_baseline` (7-day seasonal moving average)
- **Validation Protocol**: Strict purged chronological train/test split (`105,840` train rows / `18,900` holdout test rows) with zero future data leakage.
- **Engineered Features**: Multi-horizon lags (`1d, 7d, 14d, 28d`), rolling means/stds, calendar seasonality (day-of-week, month, Iranian weekend/holiday indicators), and active promotion discount flags.
- **Horizons Supported**: `24h` (1-day), `7d` (7-day), `30d` (30-day) with 90% prediction intervals (`lower_bound_cartons`, `upper_bound_cartons`).

## 2. Honest Backtest Comparison (LightGBM vs Seasonal Baseline)

| Metric | LightGBM (`lgbm-v1.0.1`) | Seasonal Moving-Average Baseline | Relative Improvement |
|---|---:|---:|---:|
| **MAE** (cartons) | **3.8903** | 7.6338 | **-49.0%** |
| **RMSE** (cartons) | **5.4580** | 11.2427 | **-51.5%** |
| **WAPE** | **9.13% (`0.0913`)** | 17.92% (`0.1792`) | **-49.0%** |
| **Outperforms Baseline** | **`true`** | — | Verified |

## 3. Regional Hub WAPE Breakdown (Sample)
- **Tehran (`THR`)**: WAPE `8.70%` (MAE `5.06`)
- **Mashhad (`MSH`)**: WAPE `8.76%` (MAE `4.50`)
- **Isfahan (`ISF`)**: WAPE `8.86%` (MAE `3.89`)
- **Tehran Central DC (`THR-DC`)**: WAPE `8.92%` (MAE `5.58`)
- **Shiraz (`SHZ`)**: WAPE `8.95%` (MAE `3.38`)
- **Tabriz (`TBZ`)**: WAPE `8.98%` (MAE `3.56`)
- **Semnan (`SMN`)**: WAPE `10.04%` (MAE `2.39`)
- **Qom (`QOM`)**: WAPE `10.44%` (MAE `2.88`)

## 4. Stockout Risk & Anomaly Detection
- Stockout risk engine (`ai-service/forecasting/risk.py`) computes `days_of_cover`, `projected_shortage_cartons`, `risk_score`, and `LOW | MEDIUM | HIGH | CRITICAL` classification.
- Transport cost anomaly detection (`ai-service/forecasting/anomaly.py`) implements both `IsolationForest` and `Z-score` baseline providers, verified in `test_forecasting.py`.
