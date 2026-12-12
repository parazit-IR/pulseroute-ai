"""Service health inspection adapter bypassing HTTP proxies for localhost checks."""
from __future__ import annotations

import json
import socket
import time
import urllib.error
import urllib.request
from pathlib import Path
from typing import Any, Dict


class ServiceHealthAdapter:
    def __init__(self, workspace_root: Path) -> None:
        self.workspace_root = workspace_root
        cfg_path = workspace_root / "harness" / "config" / "harness_config.json"
        cfg = json.loads(cfg_path.read_text(encoding="utf-8")) if cfg_path.exists() else {}
        self.services: Dict[str, Dict[str, Any]] = cfg.get("services", {})
        # Explicit proxy-free opener so HTTP_PROXY never intercepts 127.0.0.1 checks
        self.opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))

    def check_tcp(self, host: str, port: int, timeout: float = 2.0) -> Dict[str, Any]:
        start = time.monotonic()
        try:
            with socket.create_connection((host, port), timeout=timeout):
                return {
                    "healthy": True,
                    "latency_ms": int((time.monotonic() - start) * 1000),
                    "detail": f"TCP {host}:{port} reachable",
                }
        except OSError as exc:
            return {
                "healthy": False,
                "latency_ms": int((time.monotonic() - start) * 1000),
                "detail": str(exc),
            }

    def check_http(self, url: str, timeout: float = 3.0) -> Dict[str, Any]:
        start = time.monotonic()
        req = urllib.request.Request(url, method="GET")
        try:
            with self.opener.open(req, timeout=timeout) as resp:
                code = resp.getcode()
                body = resp.read(512).decode("utf-8", errors="replace")
                return {
                    "healthy": 200 <= code < 400,
                    "status_code": code,
                    "latency_ms": int((time.monotonic() - start) * 1000),
                    "detail": body[:200],
                }
        except urllib.error.HTTPError as exc:
            return {
                "healthy": False,
                "status_code": exc.code,
                "latency_ms": int((time.monotonic() - start) * 1000),
                "detail": str(exc),
            }
        except Exception as exc:  # noqa: BLE001
            return {
                "healthy": False,
                "status_code": None,
                "latency_ms": int((time.monotonic() - start) * 1000),
                "detail": str(exc),
            }

    def inspect_all(self) -> Dict[str, Dict[str, Any]]:
        results: Dict[str, Dict[str, Any]] = {}
        for name, spec in self.services.items():
            if "health_url" in spec:
                results[name] = self.check_http(spec["health_url"])
            else:
                results[name] = self.check_tcp(spec["host"], int(spec["port"]))
        return results
