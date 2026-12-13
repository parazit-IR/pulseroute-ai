"""
Machine Learning Demand Forecasting Providers:
- LightGbmForecastProvider (Genuine LightGBM multi-horizon regressor with conformal 90% intervals,
  purged chronological splits, rolling backtesting, persistence, versioning, and degradation detection)
- SeasonalMovingAverageForecastProvider (Transparent weekly seasonal moving-average baseline)
"""
from __future__ import annotations

import json
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

import joblib
import lightgbm as lgb
import numpy as np
import pandas as pd

from providers.ports import ForecastProvider, ProviderMetadata

from .features import (
    CATEGORICAL_FEATURES,
    FEATURE_COLUMNS,
    build_feature_frame,
    build_inference_feature_rows,
    validate_and_clean_sales_dataframe,
)
from .metrics import compute_group_error_breakdown, compute_regression_metrics

ARTIFACTS_DIR = Path(__file__).resolve().parent / "artifacts"
HORIZON_LABELS = {1: "24h", 7: "7d", 30: "30d"}


def _baseline_daily_prediction(df: pd.DataFrame) -> np.ndarray:
    """Naive weekly seasonal moving average over raw past observed sales (unadjusted for promos/stockouts)."""
    grp_obs = df.groupby(["warehouse_code", "product_sku"], sort=False)["observed_sales_cartons"]
    raw_lag7 = grp_obs.shift(7)
    raw_lag14 = grp_obs.shift(14)
    raw_lag28 = grp_obs.shift(28)
    raw_roll7 = grp_obs.transform(lambda s: s.shift(1).rolling(7, min_periods=1).mean())

    l7 = raw_lag7.fillna(raw_roll7).to_numpy(dtype=float)
    l14 = raw_lag14.fillna(raw_roll7).to_numpy(dtype=float)
    l28 = raw_lag28.fillna(raw_roll7).to_numpy(dtype=float)
    return np.maximum(0.0, (l7 + l14 + l28) / 3.0)


def _chronological_horizon_masks(
    dates_series: pd.Series,
    unique_dates: List[pd.Timestamp],
    horizon_days: int,
) -> Tuple[pd.Series, pd.Series, pd.Series]:
    """
    Purged chronological Train / Validation / Test split masks for horizon H.
    Guarantees 100% zero overlap between [d, d + H - 1] target intervals across splits!
    """
    n_dates = len(unique_dates)
    warmup_idx = min(28, max(7, n_dates // 8))
    test_span = min(45, max(14, (n_dates - warmup_idx) // 6))
    val_span = min(40, max(12, (n_dates - warmup_idx) // 7))

    max_valid_start_idx = n_dates - horizon_days
    test_start_idx = max(warmup_idx + val_span + 2 * horizon_days, max_valid_start_idx - test_span + 1)
    if test_start_idx > max_valid_start_idx:
        test_start_idx = max(warmup_idx + 2, max_valid_start_idx - max(3, test_span // 3))

    test_start_date = unique_dates[test_start_idx]
    val_last_allowed_start = test_start_date - timedelta(days=horizon_days)
    val_start_date = val_last_allowed_start - timedelta(days=max(7, val_span - 1))
    train_last_allowed_start = val_start_date - timedelta(days=horizon_days)
    warmup_date = unique_dates[warmup_idx]

    max_date = unique_dates[-1]
    end_dates = dates_series + pd.to_timedelta(horizon_days - 1, unit="D")

    train_mask = (dates_series >= warmup_date) & (dates_series <= train_last_allowed_start)
    val_mask = (dates_series >= val_start_date) & (dates_series <= val_last_allowed_start)
    test_mask = (dates_series >= test_start_date) & (end_dates <= max_date)
    return train_mask, val_mask, test_mask


class SeasonalMovingAverageForecastProvider(ForecastProvider):
    """Deterministic weekly seasonal moving-average baseline forecast provider."""

    def __init__(self, artifacts_dir: Path = ARTIFACTS_DIR) -> None:
        self.artifacts_dir = artifacts_dir
        self.model_version = "seasonal-ma-v1.0"
        self._clean_history: Optional[pd.DataFrame] = None
        self._interval_quantiles: Dict[int, Tuple[float, float]] = {
            1: (-0.24, 0.26),
            7: (-0.20, 0.22),
            30: (-0.18, 0.20),
        }

    def set_history(self, sales_records: List[Dict[str, Any]]) -> None:
        self._clean_history = validate_and_clean_sales_dataframe(sales_records)

    def train_and_evaluate(self, sales_records: List[Dict[str, Any]], seed: int = 42) -> Dict[str, Any]:
        clean_df = validate_and_clean_sales_dataframe(sales_records)
        self._clean_history = clean_df
        feat_df, _ = build_feature_frame(clean_df)
        unique_dates = sorted(feat_df["date"].unique())

        train_mask, val_mask, test_mask = _chronological_horizon_masks(feat_df["date"], unique_dates, horizon_days=1)
        daily_base = _baseline_daily_prediction(feat_df)
        feat_df["baseline_pred_1d"] = daily_base

        val_df = feat_df[val_mask]
        if not val_df.empty:
            rel_res = (val_df["eval_target_1d"].to_numpy() - val_df["baseline_pred_1d"].to_numpy()) / np.maximum(
                val_df["baseline_pred_1d"].to_numpy(), 5.0
            )
            self._interval_quantiles[1] = (float(np.quantile(rel_res, 0.05)), float(np.quantile(rel_res, 0.95)))

        test_df = feat_df[test_mask].copy()
        metrics = compute_regression_metrics(
            test_df["eval_target_1d"].to_numpy(),
            test_df["baseline_pred_1d"].to_numpy(),
        )
        wh_errors = compute_group_error_breakdown(
            test_df, "warehouse_code", "warehouse_code", "eval_target_1d", "baseline_pred_1d"
        )
        prod_errors = compute_group_error_breakdown(
            test_df, "product_sku", "product_sku", "eval_target_1d", "baseline_pred_1d"
        )

        return {
            "model_version": self.model_version,
            "provider": "seasonal_baseline",
            "trained_at": datetime.now(timezone.utc).isoformat(),
            "train_rows": int(train_mask.sum()),
            "test_rows": int(test_mask.sum()),
            "metrics": metrics,
            "baseline_metrics": metrics,
            "outperforms_baseline": False,
            "warehouse_errors": wh_errors,
            "product_errors": prod_errors,
            "degradation_detected": False,
        }

    def predict(
        self,
        warehouse_codes: List[str],
        product_skus: List[str],
        horizons_days: List[int],
        reference_date: str,
        demand_multiplier: float = 1.0,
    ) -> Dict[str, Any]:
        if self._clean_history is None or self._clean_history.empty:
            raise RuntimeError("SeasonalMovingAverageForecastProvider has no loaded sales history.")

        ref_ts = pd.to_datetime(reference_date)
        hist = self._clean_history[self._clean_history["date"] <= ref_ts]
        if hist.empty:
            hist = self._clean_history

        if warehouse_codes:
            hist = hist[hist["warehouse_code"].isin(warehouse_codes)]
        if product_skus:
            hist = hist[hist["product_sku"].isin(product_skus)]

        predictions: List[Dict[str, Any]] = []
        for (wh, sku), grp in hist.groupby(["warehouse_code", "product_sku"], sort=False):
            s = grp.sort_values("date")["observed_sales_cartons"].to_numpy(dtype=float)
            n = len(s)
            l7 = s[-7] if n >= 7 else float(np.mean(s))
            l14 = s[-14] if n >= 14 else float(np.mean(s))
            l28 = s[-28] if n >= 28 else float(np.mean(s))
            daily_rate = max(0.0, float((l7 + l14 + l28) / 3.0))

            for h in horizons_days:
                q05, q95 = self._interval_quantiles.get(h, (-0.22, 0.24))
                raw_pred = daily_rate * float(h) * float(demand_multiplier)
                pred_int = max(0, int(round(raw_pred)))
                low_int = max(0, int(np.floor(raw_pred * (1.0 + min(-0.08, q05)))))
                high_int = max(pred_int, int(np.ceil(raw_pred * (1.0 + max(0.08, q95)))))
                predictions.append(
                    {
                        "warehouse_code": str(wh),
                        "product_sku": str(sku),
                        "horizon_days": int(h),
                        "horizon_label": HORIZON_LABELS.get(int(h), f"{h}d"),
                        "predicted_demand_cartons": pred_int,
                        "lower_bound_cartons": min(low_int, pred_int),
                        "upper_bound_cartons": max(high_int, pred_int),
                        "confidence_level": 0.9,
                    }
                )

        return {
            "model_version": self.model_version,
            "provider": "seasonal_baseline",
            "generated_at": datetime.now(timezone.utc).isoformat(),
            "predictions": predictions,
        }

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(name="seasonal_baseline", category="forecast", is_deterministic_mock=False, requires_network=False)


class LightGbmForecastProvider(ForecastProvider):
    """
    Genuine LightGBM multi-horizon demand forecasting provider with:
    - Leakage-free shifted lag & rolling features + causal stockout demand adjustment
    - Horizon-purged chronological Train / Val / Test splits
    - 3-fold expanding origin rolling backtest
    - Conformal calibrated 90% prediction intervals
    - Persistence via joblib + retraining history & degradation detection
    """

    def __init__(self, artifacts_dir: Path = ARTIFACTS_DIR) -> None:
        self.artifacts_dir = artifacts_dir
        self.artifacts_dir.mkdir(parents=True, exist_ok=True)
        self.models_by_horizon: Dict[int, lgb.LGBMRegressor] = {}
        self.interval_quantiles: Dict[int, Tuple[float, float]] = {}
        self.vocab: Dict[str, Dict[str, int]] = {}
        self.model_version: str = "lgbm-untrained"
        self.last_evaluation: Optional[Dict[str, Any]] = None
        self._clean_history: Optional[pd.DataFrame] = None
        self._try_load_persisted()

    def _bundle_path(self) -> Path:
        return self.artifacts_dir / "lgbm_forecast_latest.joblib"

    def _metadata_path(self) -> Path:
        return self.artifacts_dir / "lgbm_metadata_latest.json"

    def _history_path(self) -> Path:
        return self.artifacts_dir / "retraining_history.json"

    def _try_load_persisted(self) -> bool:
        b_path = self._bundle_path()
        if not b_path.exists():
            return False
        try:
            bundle = joblib.load(b_path)
            self.models_by_horizon = bundle["models_by_horizon"]
            self.interval_quantiles = bundle["interval_quantiles"]
            self.vocab = bundle["vocab"]
            self.model_version = bundle["model_version"]
            self.last_evaluation = bundle.get("last_evaluation")
            return True
        except Exception:
            return False

    def set_history(self, sales_records: List[Dict[str, Any]]) -> None:
        self._clean_history = validate_and_clean_sales_dataframe(sales_records)

    def _next_version(self) -> str:
        hist_path = self._history_path()
        if not hist_path.exists():
            return "lgbm-v1.0.1"
        try:
            entries = json.loads(hist_path.read_text(encoding="utf-8"))
            return f"lgbm-v1.0.{len(entries) + 1}"
        except Exception:
            return "lgbm-v1.0.1"

    def _check_and_record_history(self, eval_report: Dict[str, Any]) -> bool:
        hist_path = self._history_path()
        entries: List[Dict[str, Any]] = []
        if hist_path.exists():
            try:
                entries = json.loads(hist_path.read_text(encoding="utf-8"))
            except Exception:
                entries = []

        new_wape = float(eval_report["metrics"]["wape"])
        base_wape = float(eval_report["baseline_metrics"]["wape"])
        degradation = new_wape > base_wape
        if entries:
            best_prev_wape = min(float(e["wape"]) for e in entries if "wape" in e)
            if new_wape > best_prev_wape * 1.15:
                degradation = True

        entries.append(
            {
                "model_version": eval_report["model_version"],
                "trained_at": eval_report["trained_at"],
                "mae": eval_report["metrics"]["mae"],
                "rmse": eval_report["metrics"]["rmse"],
                "wape": new_wape,
                "baseline_wape": base_wape,
                "outperforms_baseline": eval_report["outperforms_baseline"],
                "degradation_detected": degradation,
            }
        )
        hist_path.write_text(json.dumps(entries, indent=2), encoding="utf-8")
        return degradation

    def _make_lgbm_regressor(self, seed: int) -> lgb.LGBMRegressor:
        return lgb.LGBMRegressor(
            objective="regression",
            n_estimators=240,
            learning_rate=0.055,
            num_leaves=31,
            min_child_samples=20,
            subsample=0.85,
            subsample_freq=1,
            colsample_bytree=0.85,
            random_state=seed,
            n_jobs=4,
            verbosity=-1,
        )

    def _run_rolling_backtest(
        self,
        feat_df: pd.DataFrame,
        unique_dates: List[pd.Timestamp],
        seed: int,
    ) -> List[Dict[str, Any]]:
        """3-fold expanding origin chronological backtest on 1d horizon."""
        n_dates = len(unique_dates)
        if n_dates < 120:
            return []

        daily_baseline = _baseline_daily_prediction(feat_df)
        feat_df = feat_df.copy()
        feat_df["_base_1d"] = daily_baseline

        fold_anchors = [int(n_dates * 0.55), int(n_dates * 0.70), int(n_dates * 0.85)]
        fold_window = min(30, max(14, n_dates // 12))
        warmup_date = unique_dates[min(28, n_dates // 8)]

        folds: List[Dict[str, Any]] = []
        for f_idx, split_idx in enumerate(fold_anchors, start=1):
            if split_idx + fold_window > n_dates:
                continue
            split_date = unique_dates[split_idx]
            end_date = unique_dates[min(n_dates - 1, split_idx + fold_window - 1)]

            tr = feat_df[(feat_df["date"] >= warmup_date) & (feat_df["date"] < split_date) & feat_df["lag_1"].notna()]
            te = feat_df[(feat_df["date"] >= split_date) & (feat_df["date"] <= end_date) & feat_df["lag_1"].notna()]
            if tr.empty or te.empty:
                continue

            model = lgb.LGBMRegressor(
                objective="regression",
                n_estimators=140,
                learning_rate=0.06,
                num_leaves=31,
                min_child_samples=20,
                random_state=seed + f_idx,
                n_jobs=4,
                verbosity=-1,
            )
            model.fit(
                tr[FEATURE_COLUMNS],
                tr["train_target_1d"],
                categorical_feature=CATEGORICAL_FEATURES,
            )
            preds = np.maximum(0.0, model.predict(te[FEATURE_COLUMNS]))
            lgbm_m = compute_regression_metrics(te["eval_target_1d"].to_numpy(), preds)
            base_m = compute_regression_metrics(te["eval_target_1d"].to_numpy(), te["_base_1d"].to_numpy())
            folds.append(
                {
                    "fold": f_idx,
                    "train_end_date": (split_date - timedelta(days=1)).strftime("%Y-%m-%d"),
                    "test_start_date": split_date.strftime("%Y-%m-%d"),
                    "test_end_date": end_date.strftime("%Y-%m-%d"),
                    "test_rows": int(len(te)),
                    "lgbm_wape": lgbm_m["wape"],
                    "baseline_wape": base_m["wape"],
                    "outperforms_baseline": bool(lgbm_m["wape"] < base_m["wape"]),
                }
            )
        return folds

    def train_and_evaluate(self, sales_records: List[Dict[str, Any]], seed: int = 42) -> Dict[str, Any]:
        clean_df = validate_and_clean_sales_dataframe(sales_records)
        self._clean_history = clean_df
        feat_df, vocab = build_feature_frame(clean_df)
        self.vocab = vocab

        unique_dates = sorted(feat_df["date"].unique())
        if len(unique_dates) < 45:
            raise ValueError(f"At least 45 chronological days required for purged training; got {len(unique_dates)}.")

        daily_baseline = _baseline_daily_prediction(feat_df)
        horizon_reports: Dict[str, Any] = {}
        trained_models: Dict[int, lgb.LGBMRegressor] = {}
        quantiles_by_h: Dict[int, Tuple[float, float]] = {}

        primary_test_df: Optional[pd.DataFrame] = None
        primary_train_rows = 0
        primary_test_rows = 0

        for h in (1, 7, 30):
            train_col = f"train_target_{h}d"
            eval_col = f"eval_target_{h}d"
            tr_mask, val_mask, te_mask = _chronological_horizon_masks(feat_df["date"], unique_dates, horizon_days=h)

            valid_mask = feat_df[train_col].notna() & feat_df[eval_col].notna() & feat_df["lag_1"].notna()
            tr_df = feat_df[tr_mask & valid_mask]
            val_df = feat_df[val_mask & valid_mask]
            te_df = feat_df[te_mask & valid_mask].copy()

            if tr_df.empty or te_df.empty:
                raise ValueError(f"Insufficient rows for horizon {h}d after chronological purge.")

            reg = self._make_lgbm_regressor(seed=seed + h)
            fit_kwargs: Dict[str, Any] = {"categorical_feature": CATEGORICAL_FEATURES}
            if not val_df.empty:
                fit_kwargs["eval_set"] = [(val_df[FEATURE_COLUMNS], val_df[train_col])]
                fit_kwargs["callbacks"] = [lgb.early_stopping(stopping_rounds=25, verbose=False)]

            reg.fit(tr_df[FEATURE_COLUMNS], tr_df[train_col], **fit_kwargs)
            trained_models[h] = reg

            # Calibrate 90% prediction interval via conformal relative residuals on validation split
            cal_df = val_df if not val_df.empty else tr_df.tail(min(2000, len(tr_df)))
            cal_pred = np.maximum(1.0, reg.predict(cal_df[FEATURE_COLUMNS]))
            rel_residuals = (cal_df[eval_col].to_numpy(dtype=float) - cal_pred) / np.maximum(cal_pred, 5.0)
            q05 = min(-0.08, float(np.quantile(rel_residuals, 0.05)))
            q95 = max(0.08, float(np.quantile(rel_residuals, 0.95)))
            quantiles_by_h[h] = (q05, q95)

            te_pred = np.maximum(0.0, reg.predict(te_df[FEATURE_COLUMNS]))
            te_base = daily_baseline[te_df.index.to_numpy()] * float(h)
            te_true = te_df[eval_col].to_numpy(dtype=float)

            lower = np.maximum(0.0, te_pred * (1.0 + q05))
            upper = np.maximum(te_pred, te_pred * (1.0 + q95))
            coverage = float(np.mean((te_true >= lower) & (te_true <= upper)))

            h_metrics = compute_regression_metrics(te_true, te_pred)
            h_base_metrics = compute_regression_metrics(te_true, te_base)

            horizon_reports[HORIZON_LABELS[h]] = {
                "horizon_days": h,
                "train_rows": int(len(tr_df)),
                "val_rows": int(len(val_df)),
                "test_rows": int(len(te_df)),
                "metrics": h_metrics,
                "baseline_metrics": h_base_metrics,
                "outperforms_baseline": bool(h_metrics["wape"] < h_base_metrics["wape"]),
                "empirical_90pct_coverage": round(coverage, 4),
            }

            if h == 1:
                te_df["lgbm_pred_1d"] = te_pred
                te_df["base_pred_1d"] = te_base
                primary_test_df = te_df
                primary_train_rows = int(len(tr_df))
                primary_test_rows = int(len(te_df))

        assert primary_test_df is not None
        self.models_by_horizon = trained_models
        self.interval_quantiles = quantiles_by_h
        self.model_version = self._next_version()

        overall_metrics = horizon_reports["24h"]["metrics"]
        baseline_metrics = horizon_reports["24h"]["baseline_metrics"]
        outperforms = bool(
            overall_metrics["wape"] < baseline_metrics["wape"]
            and overall_metrics["mae"] < baseline_metrics["mae"]
        )

        wh_errors = compute_group_error_breakdown(
            primary_test_df, "warehouse_code", "warehouse_code", "eval_target_1d", "lgbm_pred_1d"
        )
        prod_errors = compute_group_error_breakdown(
            primary_test_df, "product_sku", "product_sku", "eval_target_1d", "lgbm_pred_1d"
        )
        backtest_folds = self._run_rolling_backtest(feat_df, unique_dates, seed=seed)

        importances = dict(
            sorted(
                zip(FEATURE_COLUMNS, [int(x) for x in trained_models[1].feature_importances_]),
                key=lambda kv: kv[1],
                reverse=True,
            )[:12]
        )

        trained_at = datetime.now(timezone.utc).isoformat()
        eval_report: Dict[str, Any] = {
            "model_version": self.model_version,
            "provider": "lightgbm",
            "trained_at": trained_at,
            "train_rows": primary_train_rows,
            "test_rows": primary_test_rows,
            "metrics": overall_metrics,
            "baseline_metrics": baseline_metrics,
            "outperforms_baseline": outperforms,
            "warehouse_errors": wh_errors,
            "product_errors": prod_errors,
            "horizon_evaluations": horizon_reports,
            "rolling_backtest_folds": backtest_folds,
            "top_feature_importances": importances,
            "degradation_detected": False,
        }
        degradation = self._check_and_record_history(eval_report)
        eval_report["degradation_detected"] = degradation
        self.last_evaluation = eval_report

        joblib.dump(
            {
                "model_version": self.model_version,
                "models_by_horizon": self.models_by_horizon,
                "interval_quantiles": self.interval_quantiles,
                "vocab": self.vocab,
                "last_evaluation": eval_report,
            },
            self._bundle_path(),
        )
        self._metadata_path().write_text(json.dumps(eval_report, indent=2), encoding="utf-8")
        return eval_report

    def predict(
        self,
        warehouse_codes: List[str],
        product_skus: List[str],
        horizons_days: List[int],
        reference_date: str,
        demand_multiplier: float = 1.0,
    ) -> Dict[str, Any]:
        if not self.models_by_horizon:
            raise RuntimeError("LightGbmForecastProvider model is not trained yet. Call train_and_evaluate first.")
        if self._clean_history is None or self._clean_history.empty:
            raise RuntimeError("LightGbmForecastProvider requires historical sales records loaded via set_history or train_and_evaluate.")

        inf_df = build_inference_feature_rows(
            clean_history_df=self._clean_history,
            warehouse_codes=warehouse_codes,
            product_skus=product_skus,
            reference_date=reference_date,
            vocab=self.vocab,
        )
        if inf_df.empty:
            return {
                "model_version": self.model_version,
                "provider": "lightgbm",
                "generated_at": datetime.now(timezone.utc).isoformat(),
                "predictions": [],
            }

        predictions: List[Dict[str, Any]] = []
        x_inf = inf_df[FEATURE_COLUMNS]

        for h in horizons_days:
            h_int = int(h)
            if h_int in self.models_by_horizon:
                raw_preds = np.maximum(0.0, self.models_by_horizon[h_int].predict(x_inf))
                q05, q95 = self.interval_quantiles.get(h_int, (-0.15, 0.16))
            else:
                # Scale from closest trained horizon if arbitrary horizon requested
                raw_preds = np.maximum(0.0, self.models_by_horizon[1].predict(x_inf)) * float(h_int)
                q05, q95 = self.interval_quantiles.get(7, (-0.16, 0.18))

            scaled_preds = raw_preds * float(demand_multiplier)
            for idx, row in inf_df.iterrows():
                val = float(scaled_preds[idx])
                pred_int = max(0, int(round(val)))
                # Combine conformal quantile with local recent volatility
                vol_pad = float(row["roll_std_7"]) * np.sqrt(max(1.0, float(h_int))) * 0.35 * float(demand_multiplier)
                low_int = max(0, int(np.floor(val * (1.0 + q05) - vol_pad)))
                high_int = max(pred_int, int(np.ceil(val * (1.0 + q95) + vol_pad)))

                predictions.append(
                    {
                        "warehouse_code": str(row["warehouse_code"]),
                        "product_sku": str(row["product_sku"]),
                        "horizon_days": h_int,
                        "horizon_label": HORIZON_LABELS.get(h_int, f"{h_int}d"),
                        "predicted_demand_cartons": pred_int,
                        "lower_bound_cartons": min(low_int, pred_int),
                        "upper_bound_cartons": max(high_int, pred_int),
                        "confidence_level": 0.9,
                    }
                )

        return {
            "model_version": self.model_version,
            "provider": "lightgbm",
            "generated_at": datetime.now(timezone.utc).isoformat(),
            "predictions": predictions,
        }

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(name="lightgbm", category="forecast", is_deterministic_mock=False, requires_network=False)
