"""Bounded, workspace-restricted command execution adapter with secret redaction."""
from __future__ import annotations

import json
import os
import re
import subprocess
import time
from datetime import datetime, timezone
from pathlib import Path
from typing import Dict, List, Optional, Sequence

from harness.contracts.schemas import ToolExecutionResult


class WorkspaceBoundaryError(PermissionError):
    """Raised when a command attempts to execute outside approved roots."""


class CommandAdapter:
    def __init__(self, workspace_root: Path) -> None:
        self.workspace_root = workspace_root.resolve()
        cfg_path = self.workspace_root / "harness" / "config" / "harness_config.json"
        if cfg_path.exists():
            cfg = json.loads(cfg_path.read_text(encoding="utf-8"))
        else:
            cfg = {}
        self.allowed_roots = [
            Path(p).resolve() for p in cfg.get("allowed_roots", [str(self.workspace_root), "/tmp"])
        ]
        self.default_timeout = int(cfg.get("default_timeout_seconds", 300))
        self.redaction_patterns = [
            re.compile(pat) for pat in cfg.get("secret_redaction_patterns", [])
        ]

    def redact(self, text: str) -> str:
        if not text:
            return ""
        redacted = text
        for pattern in self.redaction_patterns:
            redacted = pattern.sub("[REDACTED]", redacted)
        return redacted

    def _verify_cwd(self, cwd: Path) -> Path:
        resolved = cwd.resolve()
        if not any(
            resolved == root or root in resolved.parents for root in self.allowed_roots
        ):
            raise WorkspaceBoundaryError(
                f"Directory {resolved} is outside authorized roots {self.allowed_roots}"
            )
        return resolved

    def run(
        self,
        args: Sequence[str],
        cwd: Optional[Path] = None,
        timeout_seconds: Optional[int] = None,
        extra_env: Optional[Dict[str, str]] = None,
    ) -> ToolExecutionResult:
        target_cwd = self._verify_cwd(cwd or self.workspace_root)
        timeout = timeout_seconds or self.default_timeout
        tool_name = args[0] if args else "unknown"
        cmd_display = self.redact(" ".join(args))
        ts = datetime.now(timezone.utc).isoformat()

        env = {
            k: v
            for k, v in os.environ.items()
            if not any(s in k.upper() for s in ("AWS_SECRET", "PRIVATE_KEY", "GITHUB_TOKEN"))
        }
        env.setdefault(
            "NO_PROXY",
            "localhost,127.0.0.1,::1,backend,ai-service,frontend,postgres,redis,ollama",
        )
        env.setdefault("no_proxy", env["NO_PROXY"])
        if extra_env:
            env.update(extra_env)

        start = time.monotonic()
        try:
            proc = subprocess.run(
                list(args),
                cwd=str(target_cwd),
                capture_output=True,
                text=True,
                timeout=timeout,
                env=env,
            )
            duration_ms = int((time.monotonic() - start) * 1000)
            status = "SUCCESS" if proc.returncode == 0 else "FAILED"
            return ToolExecutionResult(
                tool=tool_name,
                command=cmd_display,
                returncode=proc.returncode,
                status=status,
                duration_ms=duration_ms,
                stdout=self.redact(proc.stdout[-8000:]),
                stderr=self.redact(proc.stderr[-8000:]),
                timestamp=ts,
                error_category=None if proc.returncode == 0 else "NON_ZERO_EXIT",
            )
        except subprocess.TimeoutExpired as exc:
            duration_ms = int((time.monotonic() - start) * 1000)
            return ToolExecutionResult(
                tool=tool_name,
                command=cmd_display,
                returncode=-1,
                status="TIMEOUT",
                duration_ms=duration_ms,
                stdout=self.redact((exc.stdout or "")[-4000:] if isinstance(exc.stdout, str) else ""),
                stderr=f"Command timed out after {timeout}s",
                timestamp=ts,
                error_category="TIMEOUT",
            )
        except Exception as exc:  # noqa: BLE001
            duration_ms = int((time.monotonic() - start) * 1000)
            return ToolExecutionResult(
                tool=tool_name,
                command=cmd_display,
                returncode=-2,
                status="FAILED",
                duration_ms=duration_ms,
                stdout="",
                stderr=self.redact(str(exc)),
                timestamp=ts,
                error_category="EXECUTION_EXCEPTION",
            )
