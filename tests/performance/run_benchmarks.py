"""Honest, reproducible API, ML inference, and OR-Tools performance benchmarks."""
from __future__ import annotations

import json
import os
import statistics
import time
from datetime import datetime, timezone
from pathlib import Path
from typing import Callable, Dict, List

import httpx


BACKEND_URL = os.environ.get("BACKEND_URL", "http://127.0.0.1:8080")
AI_URL = os.environ.get("AI_SERVICE_URL", "http://127.0.0.1:8000")
REPO_ROOT = Path(__file__).resolve().parents[2]


def percentile(values: List[float], pct: float) -> float:
    if not values:
        return 0.0
    ordered = sorted(values)
    idx = min(len(ordered) - 1, max(0, int(round((pct / 100.0) * (len(ordered) - 1)))))
    return round(ordered[idx], 2)


def measure_operation(name: str, iterations: int, fn: Callable[[], None]) -> Dict[str, object]:
    latencies_ms: List[float] = []
    errors = 0
    # Warm-up
    try:
        fn()
    except Exception:  # noqa: BLE001
        pass

    start_wall = time.monotonic()
    for _ in range(iterations):
        t0 = time.monotonic()
        try:
            fn()
            latencies_ms.append((time.monotonic() - t0) * 1000.0)
        except Exception:  # noqa: BLE001
            errors += 1
    total_s = max(1e-6, time.monotonic() - start_wall)
    return {
        "operation": name,
        "iterations": iterations,
        "errors": errors,
        "throughput_rps": round(iterations / total_s, 2),
        "mean_ms": round(statistics.mean(latencies_ms), 2) if latencies_ms else None,
        "p50_ms": percentile(latencies_ms, 50),
        "p95_ms": percentile(latencies_ms, 95),
        "p99_ms": percentile(latencies_ms, 99),
        "max_ms": round(max(latencies_ms), 2) if latencies_ms else None,
    }


def read_host_resource_snapshot() -> Dict[str, object]:
    mem_total_mb = 0
    mem_avail_mb = 0
    load_avg = os.getloadavg() if hasattr(os, "getloadavg") else (0.0, 0.0, 0.0)
    try:
        with open("/proc/meminfo", "r", encoding="utf-8") as fh:
            for ln in fh:
                if ln.startswith("MemTotal:"):
                    mem_total_mb = int(ln.split()[1]) // 1024
                elif ln.startswith("MemAvailable:"):
                    mem_avail_mb = int(ln.split()[1]) // 1024
    except OSError:
        pass
    return {
        "cpu_count": os.cpu_count(),
        "load_avg_1m_5m_15m": [round(x, 2) for x in load_avg],
        "memory_total_mb": mem_total_mb,
        "memory_used_mb": mem_total_mb - mem_avail_mb,
        "memory_available_mb": mem_avail_mb,
    }


def main() -> None:
    with httpx.Client(trust_env=False, timeout=30.0) as client:
        tok = client.post(
            f"{BACKEND_URL}/api/v1/auth/login",
            json={"username": "manager", "password": "Manager@1234"},
        ).json()["token"]
        headers = {"Authorization": f"Bearer {tok}"}

        benchmarks = [
            measure_operation(
                "GET /api/v1/dashboard/summary",
                25,
                lambda: client.get(f"{BACKEND_URL}/api/v1/dashboard/summary", headers=headers).raise_for_status(),
            ),
            measure_operation(
                "GET /api/v1/inventory (paginated)",
                25,
                lambda: client.get(f"{BACKEND_URL}/api/v1/inventory?size=50", headers=headers).raise_for_status(),
            ),
            measure_operation(
                "GET /api/v1/forecasts (LightGBM predictions)",
                20,
                lambda: client.get(f"{BACKEND_URL}/api/v1/forecasts?warehouseCode=MSH", headers=headers).raise_for_status(),
            ),
            measure_operation(
                "POST /api/v1/optimization/mashhad-fixture (OR-Tools CP-SAT)",
                20,
                lambda: client.post(f"{BACKEND_URL}/api/v1/optimization/mashhad-fixture", headers=headers).raise_for_status(),
            ),
            measure_operation(
                "POST /api/v1/optimization/routes (OR-Tools VRP)",
                10,
                lambda: client.post(
                    f"{BACKEND_URL}/api/v1/optimization/routes",
                    headers=headers,
                    json={"depotCode": "THR-DC", "vehicleCount": 3},
                ).raise_for_status(),
            ),
            measure_operation(
                "POST /api/v1/knowledge/search (Bilingual RAG retrieval)",
                15,
                lambda: client.post(
                    f"{BACKEND_URL}/api/v1/knowledge/search",
                    headers=headers,
                    json={"query": "emergency inventory transfer safety stock policy", "topK": 4},
                ).raise_for_status(),
            ),
        ]

    report = {
        "measured_at": datetime.now(timezone.utc).isoformat(),
        "environment": read_host_resource_snapshot(),
        "targets": {
            "dashboard_api_p95_ms_target": 500,
            "ortools_cpsat_p95_ms_target": 1500,
            "rag_search_p95_ms_target": 800,
        },
        "benchmarks": benchmarks,
    }
    out_path = REPO_ROOT / "reports" / "performance_benchmarks.json"
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(json.dumps(report, indent=2), encoding="utf-8")
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
