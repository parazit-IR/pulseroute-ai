"""Dynamic tool and hardware capability detection for the engineering harness."""
from __future__ import annotations

import json
import os
import platform
import shutil
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Dict, Tuple

from harness.adapters.command_adapter import CommandAdapter
from harness.contracts.schemas import CapabilityReport


TOOL_PROBES: Dict[str, Tuple[str, ...]] = {
    "git": ("git", "--version"),
    "java": ("java", "-version"),
    "mvn": ("mvn", "-version"),
    "python3": ("python3", "--version"),
    "pip": ("python3", "-m", "pip", "--version"),
    "node": ("node", "-v"),
    "npm": ("npm", "-v"),
    "docker": ("docker", "--version"),
    "docker_compose": ("docker", "compose", "version"),
    "psql": ("psql", "--version"),
    "ollama": ("ollama", "--version"),
    "google_chrome": ("google-chrome", "--version"),
    "agy": ("agy", "--version"),
    "zip": ("zip", "-v"),
}


class CapabilityDetector:
    def __init__(self, workspace_root: Path) -> None:
        self.workspace_root = workspace_root
        self.cmd = CommandAdapter(workspace_root)

    def _read_memory_mb(self) -> Tuple[int, int]:
        total_kb = 0
        avail_kb = 0
        try:
            with open("/proc/meminfo", "r", encoding="utf-8") as fh:
                for line in fh:
                    if line.startswith("MemTotal:"):
                        total_kb = int(line.split()[1])
                    elif line.startswith("MemAvailable:"):
                        avail_kb = int(line.split()[1])
        except OSError:
            pass
        return total_kb // 1024, avail_kb // 1024

    def detect(self, persist: bool = True) -> CapabilityReport:
        total_mb, avail_mb = self._read_memory_mb()
        disk_usage = shutil.disk_usage(self.workspace_root)
        disk_free_gb = round(disk_usage.free / (1024**3), 2)

        tools_info: Dict[str, Dict[str, Any]] = {}
        for name, probe in TOOL_PROBES.items():
            binary = probe[0]
            resolved = shutil.which(binary)
            if not resolved:
                tools_info[name] = {"available": False, "path": None, "version": None}
                continue
            res = self.cmd.run(list(probe), timeout_seconds=10)
            raw_out = (res.stdout or res.stderr).strip().splitlines()
            first_line = raw_out[0] if raw_out else "detected"
            tools_info[name] = {
                "available": res.returncode == 0 or name == "ollama",
                "path": resolved,
                "version": first_line[:160],
            }

        report = CapabilityReport(
            timestamp=datetime.now(timezone.utc).isoformat(),
            platform_info=platform.platform(),
            cpu_count=os.cpu_count() or 1,
            memory_total_mb=total_mb,
            memory_available_mb=avail_mb,
            disk_free_gb=disk_free_gb,
            tools=tools_info,
            services={},
        )

        if persist:
            for out_path in (
                self.workspace_root / ".mission" / "reports" / "capabilities.json",
                self.workspace_root / "harness" / "reports" / "capabilities.json",
            ):
                out_path.parent.mkdir(parents=True, exist_ok=True)
                out_path.write_text(json.dumps(report.to_dict(), indent=2), encoding="utf-8")

        return report
