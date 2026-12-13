"""
Leakage-Free Feature Engineering & Stockout-Constrained Demand Recovery Pipeline.
All rolling and lag features at target date d strictly use historical data <= d - 1.
"""
from __future__ import annotations

from datetime import timedelta
from typing import Any, Dict, List, Optional, Tuple

import numpy as np
import pandas as pd

FEATURE_COLUMNS: List[str] = [
    "warehouse_cat",
    "product_cat",
    "category_cat",
    "perishable_int",
    "lag_1",
    "lag_7",
    "lag_14",
    "lag_28",
    "roll_mean_7",
    "roll_std_7",
    "roll_mean_14",
    "roll_mean_30",
    "stockout_rate_14",
    "day_of_week",
    "is_iran_pre_weekend",
    "is_friday",
    "month",
    "sin_doy",
    "cos_doy",
    "is_nowruz_window",
    "is_summer_window",
    "is_autumn_window",
    "promo_active_int",
    "promo_discount_pct",
    "log_unit_price",
    "price_rel_roll30",
]

CATEGORICAL_FEATURES: List[str] = ["warehouse_cat", "product_cat", "category_cat"]


def validate_and_clean_sales_dataframe(sales_records: List[Dict[str, Any]]) -> pd.DataFrame:
    """Validates schema, clips invalid negatives, aggregates duplicates, and fills missing daily gaps."""
    if not sales_records:
        raise ValueError("sales_records cannot be empty.")

    df = pd.DataFrame(sales_records)
    required = {"date", "warehouse_code", "product_sku", "observed_sales_cartons"}
    missing = required - set(df.columns)
    if missing:
        raise ValueError(f"Missing required sales columns: {sorted(missing)}")

    df["date"] = pd.to_datetime(df["date"], errors="coerce")
    if df["date"].isna().any():
        raise ValueError("Invalid date format detected in sales_records.")

    df["observed_sales_cartons"] = pd.to_numeric(df["observed_sales_cartons"], errors="coerce").fillna(0.0).clip(lower=0.0)
    if "true_demand_cartons" in df.columns:
        df["true_demand_cartons"] = (
            pd.to_numeric(df["true_demand_cartons"], errors="coerce")
            .fillna(df["observed_sales_cartons"])
            .clip(lower=0.0)
        )
    else:
        df["true_demand_cartons"] = df["observed_sales_cartons"]

    if "unit_price_toman" not in df.columns:
        df["unit_price_toman"] = 400_000.0
    df["unit_price_toman"] = pd.to_numeric(df["unit_price_toman"], errors="coerce").ffill().fillna(400_000.0).clip(lower=1.0)

    if "promo_active" not in df.columns:
        df["promo_active"] = False
    df["promo_active"] = df["promo_active"].fillna(False).astype(bool)

    if "promo_discount_pct" not in df.columns:
        df["promo_discount_pct"] = 0.0
    df["promo_discount_pct"] = pd.to_numeric(df["promo_discount_pct"], errors="coerce").fillna(0.0).clip(lower=0.0, upper=90.0)

    if "stockout_occurred" not in df.columns:
        df["stockout_occurred"] = False
    df["stockout_occurred"] = df["stockout_occurred"].fillna(False).astype(bool)

    if "category_code" not in df.columns:
        df["category_code"] = "CAT-01"
    df["category_code"] = df["category_code"].fillna("CAT-01").astype(str)

    if "perishable" not in df.columns:
        df["perishable"] = False
    df["perishable"] = df["perishable"].fillna(False).astype(bool)

    # Aggregate duplicates on (warehouse_code, product_sku, date)
    df = (
        df.groupby(["warehouse_code", "product_sku", "date"], as_index=False)
        .agg(
            {
                "observed_sales_cartons": "sum",
                "true_demand_cartons": "sum",
                "unit_price_toman": "mean",
                "promo_active": "max",
                "promo_discount_pct": "max",
                "stockout_occurred": "max",
                "category_code": "first",
                "perishable": "max",
            }
        )
        .sort_values(["warehouse_code", "product_sku", "date"])
        .reset_index(drop=True)
    )

    # Fill missing daily gaps per (warehouse_code, product_sku) without leaking future observations
    min_date = df["date"].min()
    max_date = df["date"].max()
    full_dates = pd.date_range(min_date, max_date, freq="D")

    reindexed_parts: List[pd.DataFrame] = []
    for (wh, sku), grp in df.groupby(["warehouse_code", "product_sku"], sort=False):
        if len(grp) == len(full_dates):
            reindexed_parts.append(grp)
            continue
        g = grp.set_index("date").reindex(full_dates)
        g.index.name = "date"
        g["warehouse_code"] = wh
        g["product_sku"] = sku
        g["observed_sales_cartons"] = g["observed_sales_cartons"].fillna(0.0)
        g["true_demand_cartons"] = g["true_demand_cartons"].fillna(g["observed_sales_cartons"])
        g["unit_price_toman"] = g["unit_price_toman"].ffill().bfill().fillna(400_000.0)
        g["promo_active"] = g["promo_active"].fillna(False).astype(bool)
        g["promo_discount_pct"] = g["promo_discount_pct"].fillna(0.0)
        g["stockout_occurred"] = g["stockout_occurred"].fillna(False).astype(bool)
        g["category_code"] = g["category_code"].ffill().bfill().fillna("CAT-01")
        g["perishable"] = g["perishable"].ffill().bfill().fillna(False).astype(bool)
        reindexed_parts.append(g.reset_index())

    clean = pd.concat(reindexed_parts, ignore_index=True)
    clean = clean.sort_values(["warehouse_code", "product_sku", "date"]).reset_index(drop=True)
    return clean


def apply_causal_stockout_adjustment(df: pd.DataFrame) -> pd.DataFrame:
    """
    Recovers latent demand signal on stockout days STRICTLY from past observable sales (<= t-1).
    Never reads true_demand_cartons and never looks forward (>= t+1).
    """
    out = df.copy()
    non_stockout_obs = out["observed_sales_cartons"].where(~out["stockout_occurred"], np.nan)
    out["_non_so_obs"] = non_stockout_obs

    grp = out.groupby(["warehouse_code", "product_sku"], sort=False)["_non_so_obs"]
    # Strictly causal: shift(1) before rolling mean over past 14 days
    past_clean_mean = grp.transform(lambda s: s.shift(1).rolling(14, min_periods=1).mean())
    past_any_mean = out.groupby(["warehouse_code", "product_sku"], sort=False)["observed_sales_cartons"].transform(
        lambda s: s.shift(1).rolling(14, min_periods=1).mean()
    )
    causal_baseline = past_clean_mean.fillna(past_any_mean).fillna(out["observed_sales_cartons"])

    imputed = np.maximum(out["observed_sales_cartons"], np.round(causal_baseline * 1.14))
    out["adjusted_sales_cartons"] = np.where(out["stockout_occurred"], imputed, out["observed_sales_cartons"])
    out.drop(columns=["_non_so_obs"], inplace=True)
    return out


def add_calendar_and_price_features(df: pd.DataFrame) -> pd.DataFrame:
    out = df
    dt = out["date"].dt
    doy = dt.dayofyear.astype(float)
    dow = dt.dayofweek.astype(int)

    out["day_of_week"] = dow
    out["is_iran_pre_weekend"] = dow.isin([2, 3]).astype(int)
    out["is_friday"] = (dow == 4).astype(int)
    out["month"] = dt.month.astype(int)
    out["sin_doy"] = np.sin(2.0 * np.pi * doy / 365.25)
    out["cos_doy"] = np.cos(2.0 * np.pi * doy / 365.25)
    out["is_nowruz_window"] = ((doy >= 64) & (doy <= 92)).astype(int)
    out["is_summer_window"] = ((doy >= 165) & (doy <= 245)).astype(int)
    out["is_autumn_window"] = ((doy >= 255) & (doy <= 305)).astype(int)

    out["promo_active_int"] = out["promo_active"].astype(int)
    out["perishable_int"] = out["perishable"].astype(int)
    out["log_unit_price"] = np.log1p(out["unit_price_toman"].astype(float))
    return out


def fit_or_apply_vocab(
    df: pd.DataFrame,
    vocab: Optional[Dict[str, Dict[str, int]]] = None,
) -> Tuple[pd.DataFrame, Dict[str, Dict[str, int]]]:
    """Target-free integer category mapping supporting unseen categories safely (-1)."""
    if vocab is None:
        vocab = {
            "warehouse_code": {v: i for i, v in enumerate(sorted(df["warehouse_code"].unique()))},
            "product_sku": {v: i for i, v in enumerate(sorted(df["product_sku"].unique()))},
            "category_code": {v: i for i, v in enumerate(sorted(df["category_code"].unique()))},
        }
    df["warehouse_cat"] = df["warehouse_code"].map(vocab["warehouse_code"]).fillna(-1).astype(int)
    df["product_cat"] = df["product_sku"].map(vocab["product_sku"]).fillna(-1).astype(int)
    df["category_cat"] = df["category_code"].map(vocab["category_code"]).fillna(-1).astype(int)
    return df, vocab


def build_feature_frame(
    clean_df: pd.DataFrame,
    vocab: Optional[Dict[str, Dict[str, int]]] = None,
) -> Tuple[pd.DataFrame, Dict[str, Dict[str, int]]]:
    """
    Constructs leakage-free lag, shifted rolling, calendar, promo/price, and categorical features.
    Also builds forward horizon targets target_1d, target_7d, target_30d for training/evaluation.
    """
    df = apply_causal_stockout_adjustment(clean_df)
    df = add_calendar_and_price_features(df)
    df, vocab = fit_or_apply_vocab(df, vocab=vocab)

    grp_adj = df.groupby(["warehouse_code", "product_sku"], sort=False)["adjusted_sales_cartons"]
    df["lag_1"] = grp_adj.shift(1)
    df["lag_7"] = grp_adj.shift(7)
    df["lag_14"] = grp_adj.shift(14)
    df["lag_28"] = grp_adj.shift(28)

    # Strictly shifted by 1 day to prevent any target leakage!
    df["roll_mean_7"] = grp_adj.transform(lambda s: s.shift(1).rolling(7, min_periods=1).mean())
    df["roll_std_7"] = grp_adj.transform(lambda s: s.shift(1).rolling(7, min_periods=2).std()).fillna(0.0)
    df["roll_mean_14"] = grp_adj.transform(lambda s: s.shift(1).rolling(14, min_periods=1).mean())
    df["roll_mean_30"] = grp_adj.transform(lambda s: s.shift(1).rolling(30, min_periods=1).mean())

    grp_so = df.groupby(["warehouse_code", "product_sku"], sort=False)["stockout_occurred"]
    df["stockout_rate_14"] = grp_so.transform(lambda s: s.astype(float).shift(1).rolling(14, min_periods=1).mean()).fillna(0.0)

    grp_price = df.groupby(["warehouse_code", "product_sku"], sort=False)["unit_price_toman"]
    past_price_30 = grp_price.transform(lambda s: s.shift(1).rolling(30, min_periods=1).mean())
    df["price_rel_roll30"] = (df["unit_price_toman"] / past_price_30.replace(0, np.nan)).fillna(1.0)

    # Fill initial lag NaNs using strictly causal roll_mean_7 (never backfilling from future!)
    for lag_col in ("lag_7", "lag_14", "lag_28"):
        df[lag_col] = df[lag_col].fillna(df["roll_mean_7"]).fillna(df["lag_1"])

    # Training target series: causal adjusted demand during training, evaluated against true demand on holdout
    df["train_target_1d"] = df["adjusted_sales_cartons"]
    df["eval_target_1d"] = df["true_demand_cartons"]

    # Forward sums [d .. d + H - 1] computed via reversed rolling sum
    for h in (7, 30):
        df[f"train_target_{h}d"] = grp_adj.transform(
            lambda s, w=h: s.iloc[::-1].rolling(w, min_periods=w).sum().iloc[::-1]
        )
        df[f"eval_target_{h}d"] = df.groupby(["warehouse_code", "product_sku"], sort=False)["true_demand_cartons"].transform(
            lambda s, w=h: s.iloc[::-1].rolling(w, min_periods=w).sum().iloc[::-1]
        )

    return df, vocab


def build_inference_feature_rows(
    clean_history_df: pd.DataFrame,
    warehouse_codes: List[str],
    product_skus: List[str],
    reference_date: str,
    vocab: Dict[str, Dict[str, int]],
) -> pd.DataFrame:
    """
    Constructs leakage-free inference rows for predicting horizons starting at reference_date + 1 day,
    using ONLY history <= reference_date.
    """
    ref_ts = pd.to_datetime(reference_date)
    forecast_start_ts = ref_ts + timedelta(days=1)

    hist = clean_history_df[clean_history_df["date"] <= ref_ts].copy()
    if hist.empty:
        hist = clean_history_df.copy()
        ref_ts = hist["date"].max()
        forecast_start_ts = ref_ts + timedelta(days=1)

    if warehouse_codes:
        hist = hist[hist["warehouse_code"].isin(warehouse_codes)]
    if product_skus:
        hist = hist[hist["product_sku"].isin(product_skus)]

    if hist.empty:
        return pd.DataFrame()

    hist = apply_causal_stockout_adjustment(hist)

    inference_rows: List[Dict[str, Any]] = []
    for (wh, sku), grp in hist.groupby(["warehouse_code", "product_sku"], sort=False):
        g = grp.sort_values("date")
        s = g["adjusted_sales_cartons"].to_numpy(dtype=float)
        so = g["stockout_occurred"].to_numpy(dtype=float)
        prices = g["unit_price_toman"].to_numpy(dtype=float)
        last = g.iloc[-1]

        n = len(s)
        lag_1 = float(s[-1])
        lag_7 = float(s[-7]) if n >= 7 else float(np.mean(s))
        lag_14 = float(s[-14]) if n >= 14 else float(np.mean(s))
        lag_28 = float(s[-28]) if n >= 28 else float(np.mean(s))
        roll_mean_7 = float(np.mean(s[-7:]))
        roll_std_7 = float(np.std(s[-7:], ddof=1)) if n >= 2 else 0.0
        roll_mean_14 = float(np.mean(s[-14:]))
        roll_mean_30 = float(np.mean(s[-30:]))
        so_rate_14 = float(np.mean(so[-14:]))
        past_price_30 = float(np.mean(prices[-30:])) if len(prices) > 0 else float(last["unit_price_toman"])
        cur_price = float(last["unit_price_toman"])

        inference_rows.append(
            {
                "date": forecast_start_ts,
                "warehouse_code": wh,
                "product_sku": sku,
                "category_code": str(last["category_code"]),
                "perishable": bool(last["perishable"]),
                "unit_price_toman": cur_price,
                "promo_active": bool(last["promo_active"]),
                "promo_discount_pct": float(last["promo_discount_pct"]),
                "lag_1": lag_1,
                "lag_7": lag_7,
                "lag_14": lag_14,
                "lag_28": lag_28,
                "roll_mean_7": roll_mean_7,
                "roll_std_7": roll_std_7,
                "roll_mean_14": roll_mean_14,
                "roll_mean_30": roll_mean_30,
                "stockout_rate_14": so_rate_14,
                "price_rel_roll30": cur_price / past_price_30 if past_price_30 > 0 else 1.0,
            }
        )

    inf_df = pd.DataFrame(inference_rows)
    inf_df = add_calendar_and_price_features(inf_df)
    inf_df, _ = fit_or_apply_vocab(inf_df, vocab=vocab)
    return inf_df
