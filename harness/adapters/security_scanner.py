"""Workspace security scanner checking secrets, forbidden artifacts, and sovereign defaults."""
from __future__ import annotations

import json
import re
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Dict, List


SECRET_RULES = [
    ("PRIVATE_KEY", re.compile(r"-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----")),
    ("OPENAI_API_KEY", re.compile(r"sk-[A-Za-z0-9]{32,}")),
    ("AWS_ACCESS_KEY", re.compile(r"AKIA[0-9A-Z]{16}")),
    ("GITHUB_PAT", re.compile(r"ghp_[A-Za-z0-9]{36,}")),
    ("SLACK_TOKEN", re.compile(r"xox[baprs]-[A-Za-z0-9-]{10,}")),
]

IGNORED_DIRS = {
    ".git",
    "node_modules",
    ".venv",
    "venv",
    "target",
    "dist",
    "__pycache__",
    ".pytest_cache",
}

FORBIDDEN_BINARY_EXTENSIONS = {".gguf", ".safetensors", ".pem", ".p12", ".jks"}


class SecurityScanner:
    def __init__(self, workspace_root: Path) -> None:
        self.workspace_root = workspace_root

    def scan_workspace(self, persist: bool = True) -> Dict[str, Any]:
        findings: List[Dict[str, Any]] = []
        scanned_files = 0

        for path in self.workspace_root.rglob("*"):
            if any(part in IGNORED_DIRS for part in path.parts):
                continue
            if not path.is_file():
                continue
            rel = str(path.relative_to(self.workspace_root))
            if path.suffix.lower() in FORBIDDEN_BINARY_EXTENSIONS:
                findings.append(
                    {
                        "severity": "HIGH",
                        "rule": "FORBIDDEN_COMMITTED_ARTIFACT",
                        "file": rel,
                        "detail": f"Disallowed binary/key extension {path.suffix}",
                    }
                )
                continue
            if path.stat().st_size > 2 * 1024 * 1024:
                continue
            scanned_files += 1
            try:
                content = path.read_text(encoding="utf-8", errors="ignore")
            except OSError:
                continue

            for rule_name, regex in SECRET_RULES:
                if regex.search(content):
                    findings.append(
                        {
                            "severity": "CRITICAL",
                            "rule": rule_name,
                            "file": rel,
                            "detail": f"Matched secret pattern {rule_name}",
                        }
                    )

        env_example = self.workspace_root / ".env.example"
        sovereign_default_ok = True
        if env_example.exists():
            env_text = env_example.read_text(encoding="utf-8")
            if "APP_ALLOW_EXTERNAL_NETWORK=false" not in env_text:
                sovereign_default_ok = False
                findings.append(
                    {
                        "severity": "HIGH",
                        "rule": "EXTERNAL_NETWORK_DEFAULT",
                        "file": ".env.example",
                        "detail": "APP_ALLOW_EXTERNAL_NETWORK must default to false",
                    }
                )

        report = {
            "timestamp": datetime.now(timezone.utc).isoformat(),
            "scanned_files": scanned_files,
            "critical_count": sum(1 for f in findings if f["severity"] == "CRITICAL"),
            "high_count": sum(1 for f in findings if f["severity"] == "HIGH"),
            "sovereign_default_ok": sovereign_default_ok,
            "passed": len(findings) == 0,
            "findings": findings,
        }

        if persist:
            out_path = self.workspace_root / "harness" / "reports" / "security_scan.json"
            out_path.parent.mkdir(parents=True, exist_ok=True)
            out_path.write_text(json.dumps(report, indent=2), encoding="utf-8")

        return report
