"""
Sovereign Outbound Network Policy & Proxy Bypass Guard.
Enforces:
1. NO_PROXY=localhost,127.0.0.1,::1,postgres,redis,ai-service,backend,ollama,host.docker.internal
2. httpx.Client / httpx.AsyncClient ALWAYS created with trust_env=False so host HTTP_PROXY never intercepts local calls.
3. APP_ALLOW_EXTERNAL_NETWORK=false by default: blocks any URL whose hostname is not in APP_OUTBOUND_ALLOWLIST.
"""
from __future__ import annotations

import os
from typing import Set
from urllib.parse import urlparse

import httpx

DEFAULT_NO_PROXY = "localhost,127.0.0.1,::1,postgres,redis,ai-service,backend,ollama,host.docker.internal"
DEFAULT_OUTBOUND_ALLOWLIST = "127.0.0.1,localhost,::1,postgres,redis,ai-service,backend,ollama,host.docker.internal"


def enforce_no_proxy_env() -> str:
    existing = os.environ.get("NO_PROXY", "")
    merged = {h.strip() for h in (existing + "," + DEFAULT_NO_PROXY).split(",") if h.strip()}
    value = ",".join(sorted(merged))
    os.environ["NO_PROXY"] = value
    os.environ["no_proxy"] = value
    return value


enforce_no_proxy_env()


class SovereignNetworkPolicyError(PermissionError):
    """Raised when an outbound HTTP call violates sovereign on-premise allowlist rules."""


class SovereignNetworkGuard:
    @staticmethod
    def allow_external_network() -> bool:
        return os.environ.get("APP_ALLOW_EXTERNAL_NETWORK", "false").strip().lower() in ("true", "1", "yes")

    @staticmethod
    def allowed_hosts() -> Set[str]:
        raw = os.environ.get("APP_OUTBOUND_ALLOWLIST", DEFAULT_OUTBOUND_ALLOWLIST)
        base = {h.strip().lower() for h in raw.split(",") if h.strip()}
        base.update({"127.0.0.1", "localhost", "::1", "host.docker.internal"})
        return base

    @classmethod
    def validate_url(cls, url: str) -> str:
        parsed = urlparse(url)
        if parsed.scheme not in ("http", "https"):
            raise SovereignNetworkPolicyError(f"Disallowed URL scheme in sovereign mode: {parsed.scheme!r}")
        host = (parsed.hostname or "").strip().lower()
        if not host:
            raise SovereignNetworkPolicyError(f"Missing hostname in outbound URL: {url!r}")
        if not cls.allow_external_network() and host not in cls.allowed_hosts():
            raise SovereignNetworkPolicyError(
                f"Outbound network call to '{host}' blocked by sovereign policy "
                f"(APP_ALLOW_EXTERNAL_NETWORK=false; allowed={sorted(cls.allowed_hosts())})."
            )
        return url

    @classmethod
    def create_http_client(cls, base_url: str, timeout_seconds: float = 30.0) -> httpx.Client:
        cls.validate_url(base_url)
        enforce_no_proxy_env()
        # CRITICAL: trust_env=False prevents host HTTP_PROXY (e.g. 127.0.0.1:8118) from intercepting local calls
        return httpx.Client(base_url=base_url, timeout=timeout_seconds, trust_env=False)

    @classmethod
    def create_async_http_client(cls, base_url: str, timeout_seconds: float = 30.0) -> httpx.AsyncClient:
        cls.validate_url(base_url)
        enforce_no_proxy_env()
        return httpx.AsyncClient(base_url=base_url, timeout=timeout_seconds, trust_env=False)
