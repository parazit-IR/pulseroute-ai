"""Forecast Evaluation Metrics (MAE, RMSE, Safe WAPE) & Breakdowns."""
from __future__ import annotations

from typing import Any, Dict, List

import numpy as np
import pandas as pd


def compute_regression_metrics(y_true: np.ndarray, y_pred: np.ndarray) -> Dict[str, float]:
    yt = np.asarray(y_true, dtype=float)
    yp = np.maximum(0.0, np.asarray(y_pred, dtype=float))
    if len(yt) == 0:
        return {"mae": 0.0, "rmse": 0.0, "wape": 0.0}
    abs_err = np.abs(yt - yp)
    mae = float(np.mean(abs_err))
    rmse = float(np.sqrt(np.mean((yt - yp) ** 2)))
    denom = float(np.sum(np.abs(yt)))
    sum_abs_err = float(np.sum(abs_err))
    if denom <= 1e-9:
        wape = 0.0 if sum_abs_err <= 1e-9 else 1.0
    else:
        wape = sum_abs_err / denom
    return {
        "mae": round(mae, 4),
        "rmse": round(rmse, 4),
        "wape": round(float(wape), 4),
    }


def compute_group_error_breakdown(
    eval_df: pd.DataFrame,
    group_col: str,
    key_name: str,
    y_true_col: str,
    y_pred_col: str,
    top_n: int = 25,
) -> List[Dict[str, Any]]:
    rows: List[Dict[str, Any]] = []
    for key, grp in eval_df.groupby(group_col):
        m = compute_regression_metrics(grp[y_true_col].to_numpy(), grp[y_pred_col].to_numpy())
        rows.append(
            {
                key_name: str(key),
                "sample_count": int(len(grp)),
                "mae": m["mae"],
                "rmse": m["rmse"],
                "wape": m["wape"],
            }
        )
    rows.sort(key=lambda r: r["wape"], reverse=True)
    return rows[:top_n]
