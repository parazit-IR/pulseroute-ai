"""Security, RBAC, prompt-injection, and sovereign policy tests."""
from __future__ import annotations

from pathlib import Path

from harness.adapters.security_scanner import SecurityScanner


REPO_ROOT = Path(__file__).resolve().parents[2]


def test_workspace_has_zero_exposed_secrets_or_forbidden_binaries() -> None:
    scanner = SecurityScanner(REPO_ROOT)
    report = scanner.scan_workspace(persist=True)
    assert report["critical_count"] == 0, f"Critical secrets found: {report['findings']}"
    assert report["high_count"] == 0, f"High security findings: {report['findings']}"
    assert report["sovereign_default_ok"] is True


def test_gitignore_blocks_secrets_weights_and_caches() -> None:
    gitignore = (REPO_ROOT / ".gitignore").read_text(encoding="utf-8")
    for required_pattern in (".env", "node_modules/", "*.gguf", "*.safetensors", "backend/target/"):
        assert required_pattern in gitignore, f"Missing {required_pattern} in .gitignore"
