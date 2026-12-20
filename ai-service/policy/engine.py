"""
Authoritative Organizational Policy Engine (Phases P1-P3).

Provides deterministic bilingual (Persian & English) text normalization,
dynamic warehouse identity resolution, structured DRAFT candidate policy extraction,
policy conflict detection, effective-window evaluation, blocked-warehouse resolution,
and fail-closed policy repository adapters (InMemory & PostgreSQL via psycopg).
"""
from __future__ import annotations

import json
import os
import re
from datetime import datetime, timezone
from typing import Any, Dict, List, Optional, Sequence, Tuple

# Arabic diacritics (harakat), superscript alef, and tatweel
_DIACRITICS_RE = re.compile(r"[\u0640\u064b-\u065f\u0670]")
_WHITESPACE_RE = re.compile(r"\s+")
_CLAUSE_SPLIT_RE = re.compile(r"[\n.;؛۔]+")

# Outbound prohibition (DENY) patterns evaluated against normalized text
_DENY_PATTERNS: List[re.Pattern[str]] = [
    # Persian
    re.compile(r"خارج\s+نشود"),
    re.compile(r"خروج\s+کالا.*ممنوع"),
    re.compile(r"ممنوعیت\s+خروج"),
    re.compile(r"مسدود"),
    re.compile(r"ارسال.*ممنوع"),
    re.compile(r"انتقال.*ممنوع"),
    re.compile(r"خارج\s+نگردد"),
    # English
    re.compile(r"no\s+goods\s+may\s+be\s+dispatched"),
    re.compile(r"no\s+goods\s+may\s+be\s+transferred"),
    re.compile(r"prohibit\s+outbound"),
    re.compile(r"block\s+outbound"),
    re.compile(r"\bforbidden\b"),
    re.compile(r"\bembargo\b"),
]

# Explicit outbound permission (ALLOW) patterns evaluated against normalized text
_ALLOW_PATTERNS: List[re.Pattern[str]] = [
    # Persian
    re.compile(r"اجازه\s+خروج"),
    re.compile(r"خروج.*مجاز"),
    # English
    re.compile(r"allow\s+outbound"),
    re.compile(r"permit\s+outbound"),
    re.compile(r"outbound\s+allowed"),
]

# Word-boundary character class covering ASCII alphanumerics + Arabic/Persian letters
_TOKEN_CHAR = r"A-Za-z0-9\u0621-\u06FF"


class PolicyRepositoryUnavailableError(RuntimeError):
    """Raised when the authoritative policy repository cannot be reached (fail closed)."""


def normalize_text(text: str) -> str:
    """
    Normalize Persian and English text for deterministic policy matching:
    - lowercase
    - Arabic ي -> Persian ی
    - Arabic ك -> Persian ک
    - آ / إ / أ -> ا
    - ZWNJ (\u200c) -> space
    - strip tatweel and Arabic diacritics
    - collapse whitespace
    """
    if not text:
        return ""
    out = text.lower()
    out = out.replace("\u064a", "\u06cc")  # ي -> ی
    out = out.replace("\u0643", "\u06a9")  # ك -> ک
    out = out.replace("آ", "ا").replace("إ", "ا").replace("أ", "ا")
    out = out.replace("\u200c", " ")
    out = _DIACRITICS_RE.sub("", out)
    out = _WHITESPACE_RE.sub(" ", out).strip()
    return out


def _get_field(obj: Dict[str, Any], *keys: str) -> str:
    for key in keys:
        val = obj.get(key)
        if val is not None and str(val).strip():
            return str(val).strip()
    return ""


def _term_in_text(norm_text: str, raw_term: str, is_code: bool = False) -> bool:
    norm_term = normalize_text(raw_term)
    if not norm_term:
        return False
    escaped = re.escape(norm_term)
    if is_code:
        pattern = re.compile(rf"(?<![A-Za-z0-9\-]){escaped}(?![A-Za-z0-9\-])")
    else:
        pattern = re.compile(rf"(?<![{_TOKEN_CHAR}]){escaped}(?![{_TOKEN_CHAR}])")
    return pattern.search(norm_text) is not None


def resolve_warehouse_identities(
    text: str,
    warehouses: Sequence[Dict[str, Any]],
) -> List[str]:
    """
    Dynamically resolve warehouse codes mentioned in `text` using ONLY the supplied
    warehouse directory records (`code`, `name_en`/`nameEn`, `name_fa`/`nameFa`,
    `city_en`/`cityEn`, `city_fa`/`cityFa`).

    A city match resolves ALL warehouses located in that city.
    Returns a sorted unique list of uppercase warehouse codes.
    """
    norm_text = normalize_text(text)
    if not norm_text or not warehouses:
        return []

    # Group warehouse codes by normalized city names so a city mention resolves all its hubs
    warehouses_by_city: Dict[str, List[str]] = {}
    for wh in warehouses:
        code = _get_field(wh, "code", "warehouse_code", "warehouseCode").upper()
        if not code:
            continue
        for city_key in ("city_en", "cityEn", "city_fa", "cityFa"):
            city_val = _get_field(wh, city_key)
            if city_val:
                norm_city = normalize_text(city_val)
                warehouses_by_city.setdefault(norm_city, []).append(code)

    matched: set[str] = set()

    # 1. City-level matching resolves every warehouse in the matched city
    for norm_city, codes in warehouses_by_city.items():
        if _term_in_text(norm_text, norm_city, is_code=False):
            matched.update(codes)

    # 2. Direct code and warehouse-name matching
    for wh in warehouses:
        code = _get_field(wh, "code", "warehouse_code", "warehouseCode").upper()
        if not code:
            continue
        if _term_in_text(norm_text, code, is_code=True):
            matched.add(code)
            continue
        for name_key in ("name_en", "nameEn", "name_fa", "nameFa"):
            name_val = _get_field(wh, name_key)
            if name_val and _term_in_text(norm_text, name_val, is_code=False):
                matched.add(code)
                break

    return sorted(matched)


def extract_candidate_policies(
    text: str,
    warehouses: Sequence[Dict[str, Any]],
    source_document_code: Optional[str] = None,
    source_document_version: str = "1.0",
) -> List[Dict[str, Any]]:
    """
    Extract structured DRAFT candidate policies from Persian and English rule text.
    Never auto-activates extracted policies (`status` is always `"DRAFT"`).
    """
    if not text or not warehouses:
        return []

    clauses = [c.strip() for c in _CLAUSE_SPLIT_RE.split(text) if c.strip()]
    candidates: List[Dict[str, Any]] = []
    counter = 1

    for clause in clauses:
        norm_clause = normalize_text(clause)
        if not norm_clause:
            continue

        action: Optional[str] = None
        if any(p.search(norm_clause) for p in _DENY_PATTERNS):
            action = "DENY"
        elif any(p.search(norm_clause) for p in _ALLOW_PATTERNS):
            action = "ALLOW"

        if action is None:
            continue

        wh_codes = resolve_warehouse_identities(clause, warehouses)
        if not wh_codes:
            continue

        codes_label = ", ".join(wh_codes)
        title_en = (
            f"Outbound embargo on {codes_label}"
            if action == "DENY"
            else f"Outbound allowance on {codes_label}"
        )
        title_fa = (
            f"ممنوعیت خروج کالا از انبارهای {codes_label}"
            if action == "DENY"
            else f"مجوز خروج کالا از انبارهای {codes_label}"
        )

        candidates.append(
            {
                "policy_code": f"CAND-{counter:03d}",
                "source_document_code": source_document_code,
                "source_document_version": source_document_version,
                "original_rule": clause,
                "title_en": title_en,
                "title_fa": title_fa,
                "policy_type": "WAREHOUSE_OUTBOUND_BLOCK",
                "warehouse_codes": wh_codes,
                "action": action,
                "priority": "MANDATORY",
                "scope": "ALL_OUTBOUND_GOODS",
                "status": "DRAFT",
            }
        )
        counter += 1

    return candidates


def _parse_datetime(value: Any) -> Optional[datetime]:
    if value is None:
        return None
    if isinstance(value, datetime):
        return value if value.tzinfo is not None else value.replace(tzinfo=timezone.utc)
    raw = str(value).strip()
    if not raw:
        return None
    if raw.endswith("Z"):
        raw = raw[:-1] + "+00:00"
    try:
        dt = datetime.fromisoformat(raw)
    except ValueError:
        return None
    return dt if dt.tzinfo is not None else dt.replace(tzinfo=timezone.utc)


def _extract_warehouse_codes(policy: Dict[str, Any]) -> List[str]:
    raw_codes = policy.get("warehouse_codes")
    if raw_codes is None:
        raw_codes = policy.get("warehouseCodes")
    if raw_codes is None and policy.get("warehouse_codes_json"):
        try:
            raw_codes = json.loads(str(policy["warehouse_codes_json"]))
        except (TypeError, ValueError):
            raw_codes = []
    if isinstance(raw_codes, str):
        raw_codes = [c.strip() for c in raw_codes.split(",") if c.strip()]
    if not isinstance(raw_codes, (list, tuple, set)):
        return []
    return sorted({str(c).strip().upper() for c in raw_codes if str(c).strip()})


def _scopes_overlap(scope_a: str, scope_b: str) -> bool:
    sa = (scope_a or "ALL_OUTBOUND_GOODS").strip().upper()
    sb = (scope_b or "ALL_OUTBOUND_GOODS").strip().upper()
    return sa == sb or sa == "ALL_OUTBOUND_GOODS" or sb == "ALL_OUTBOUND_GOODS"


def _windows_overlap(policy_a: Dict[str, Any], policy_b: Dict[str, Any]) -> bool:
    start_a = _parse_datetime(policy_a.get("effective_from") or policy_a.get("effectiveFrom"))
    end_a = _parse_datetime(policy_a.get("effective_until") or policy_a.get("effectiveUntil"))
    start_b = _parse_datetime(policy_b.get("effective_from") or policy_b.get("effectiveFrom"))
    end_b = _parse_datetime(policy_b.get("effective_until") or policy_b.get("effectiveUntil"))

    if end_a is not None and start_b is not None and start_b >= end_a:
        return False
    if end_b is not None and start_a is not None and start_a >= end_b:
        return False
    return True


def detect_policy_conflicts(policies: Sequence[Dict[str, Any]]) -> List[Dict[str, Any]]:
    """
    Detect conflicting policy pairs with:
    - overlapping warehouse_codes
    - overlapping scope (ALL_OUTBOUND_GOODS overlaps all scopes)
    - overlapping effective time windows
    - opposing actions (ALLOW vs DENY)
    """
    conflicts: List[Dict[str, Any]] = []
    items = [p for p in policies if isinstance(p, dict)]

    for i in range(len(items)):
        pa = items[i]
        status_a = str(pa.get("status", "")).strip().upper()
        if status_a in ("INACTIVE", "DEPRECATED", "ARCHIVED"):
            continue
        codes_a = set(_extract_warehouse_codes(pa))
        action_a = str(pa.get("action", "")).strip().upper()
        scope_a = str(pa.get("scope", "ALL_OUTBOUND_GOODS"))

        for j in range(i + 1, len(items)):
            pb = items[j]
            status_b = str(pb.get("status", "")).strip().upper()
            if status_b in ("INACTIVE", "DEPRECATED", "ARCHIVED"):
                continue
            action_b = str(pb.get("action", "")).strip().upper()
            if {action_a, action_b} != {"ALLOW", "DENY"}:
                continue

            codes_b = set(_extract_warehouse_codes(pb))
            overlap_codes = sorted(codes_a & codes_b)
            if not overlap_codes:
                continue

            scope_b = str(pb.get("scope", "ALL_OUTBOUND_GOODS"))
            if not _scopes_overlap(scope_a, scope_b):
                continue

            if not _windows_overlap(pa, pb):
                continue

            conflicts.append(
                {
                    "policy_a": str(pa.get("policy_code", f"IDX-{i}")),
                    "policy_b": str(pb.get("policy_code", f"IDX-{j}")),
                    "overlapping_warehouses": overlap_codes,
                    "scope_a": scope_a,
                    "scope_b": scope_b,
                    "action_a": action_a,
                    "action_b": action_b,
                    "severity": "HIGH",
                    "reason": (
                        f"Conflicting {action_a} vs {action_b} rules on warehouses "
                        f"{', '.join(overlap_codes)} with overlapping scope and effective window."
                    ),
                }
            )

    return conflicts


def is_policy_effective_now(
    policy: Dict[str, Any],
    now: Optional[datetime] = None,
) -> bool:
    """
    Return True only if the policy is explicitly ACTIVE and within its effective window.
    DRAFT, APPROVED (not yet activated), INACTIVE, and expired policies return False.
    """
    if not isinstance(policy, dict):
        return False
    status = str(policy.get("status", "")).strip().upper()
    if status != "ACTIVE":
        return False

    ref_now = _parse_datetime(now) or datetime.now(timezone.utc)
    eff_from = _parse_datetime(policy.get("effective_from") or policy.get("effectiveFrom"))
    eff_until = _parse_datetime(policy.get("effective_until") or policy.get("effectiveUntil"))

    if eff_from is not None and eff_from > ref_now:
        return False
    if eff_until is not None and eff_until <= ref_now:
        return False
    return True


def summarize_applied_policy(policy: Dict[str, Any]) -> Dict[str, Any]:
    """Build a concise, deterministic applied-policy metadata dictionary."""
    raw_version = policy.get("policy_version", policy.get("version", 1))
    try:
        policy_version = int(raw_version)
    except (TypeError, ValueError):
        policy_version = 1
    return {
        "policy_code": str(policy.get("policy_code", "")),
        "policy_version": policy_version,
        "source_document_code": policy.get("source_document_code") or policy.get("sourceDocumentCode"),
        "policy_type": str(policy.get("policy_type", "WAREHOUSE_OUTBOUND_BLOCK")).upper(),
        "action": str(policy.get("action", "DENY")).upper(),
        "priority": str(policy.get("priority", "MANDATORY")).upper(),
        "scope": str(policy.get("scope", "ALL_OUTBOUND_GOODS")).upper(),
        "warehouse_codes": _extract_warehouse_codes(policy),
    }


def resolve_blocked_warehouses(
    active_policies: Optional[Sequence[Dict[str, Any]]] = None,
    explicit_blocked: Optional[Sequence[str]] = None,
    now: Optional[datetime] = None,
) -> Tuple[Dict[str, List[Dict[str, Any]]], List[Dict[str, Any]]]:
    """
    Resolve active mandatory DENY WAREHOUSE_OUTBOUND_BLOCK policies into:
      - blocked_map: Dict[UPPER_WAREHOUSE_CODE, List[policy_dict]]
      - applied_policies: deduplicated list of concise applied policy summaries

    Ignores DRAFT, APPROVED, INACTIVE, ADVISORY, ALLOW, and expired policies.
    Explicit manual blocked warehouse strings add synthetic manual block entries.
    """
    blocked_map: Dict[str, List[Dict[str, Any]]] = {}
    applied_policies: List[Dict[str, Any]] = []
    seen_policy_keys: set[Tuple[str, int]] = set()

    for pol in active_policies or []:
        if not is_policy_effective_now(pol, now=now):
            continue
        p_type = str(pol.get("policy_type") or pol.get("policyType") or "").strip().upper()
        action = str(pol.get("action", "")).strip().upper()
        priority = str(pol.get("priority", "")).strip().upper()
        if p_type != "WAREHOUSE_OUTBOUND_BLOCK" or action != "DENY" or priority != "MANDATORY":
            continue

        codes = _extract_warehouse_codes(pol)
        if not codes:
            continue

        normalized_pol = dict(pol)
        normalized_pol["warehouse_codes"] = codes
        summary = summarize_applied_policy(normalized_pol)
        key = (summary["policy_code"], summary["policy_version"])
        if key not in seen_policy_keys:
            seen_policy_keys.add(key)
            applied_policies.append(summary)

        for code in codes:
            blocked_map.setdefault(code, []).append(normalized_pol)

    for raw_code in explicit_blocked or []:
        code = str(raw_code).strip().upper()
        if not code:
            continue
        manual_code = f"MANUAL-BLOCK-{code}"
        manual_pol = {
            "policy_code": manual_code,
            "policy_version": 1,
            "source_document_code": "DIRECT_REQUEST",
            "policy_type": "WAREHOUSE_OUTBOUND_BLOCK",
            "warehouse_codes": [code],
            "action": "DENY",
            "priority": "MANDATORY",
            "scope": "ALL_OUTBOUND_GOODS",
            "status": "ACTIVE",
            "original_rule": f"Explicit outbound block requested for warehouse {code}.",
        }
        blocked_map.setdefault(code, []).append(manual_pol)
        key = (manual_code, 1)
        if key not in seen_policy_keys:
            seen_policy_keys.add(key)
            applied_policies.append(summarize_applied_policy(manual_pol))

    return blocked_map, applied_policies


class InMemoryPolicyRepository:
    """In-memory authoritative policy repository (default for offline unit tests and DEMO mode)."""

    def __init__(self, initial_policies: Optional[Sequence[Dict[str, Any]]] = None) -> None:
        self._policies: Dict[str, Dict[str, Any]] = {}
        for pol in initial_policies or []:
            self.upsert_policy(pol)

    def upsert_policy(self, policy: Dict[str, Any]) -> Dict[str, Any]:
        code = str(policy.get("policy_code", "")).strip()
        if not code:
            raise ValueError("Policy dict must contain a non-empty 'policy_code'.")
        stored = dict(policy)
        stored["warehouse_codes"] = _extract_warehouse_codes(stored)
        self._policies[code] = stored
        return stored

    def set_policies(self, policies: Sequence[Dict[str, Any]]) -> None:
        self._policies.clear()
        for pol in policies:
            self.upsert_policy(pol)

    def clear(self) -> None:
        self._policies.clear()

    def get_all_policies(self) -> List[Dict[str, Any]]:
        return [dict(p) for p in self._policies.values()]

    def list_active_policies(self, now: Optional[datetime] = None) -> List[Dict[str, Any]]:
        return [
            dict(p)
            for p in self._policies.values()
            if is_policy_effective_now(p, now=now)
        ]


class PostgresPolicyRepository:
    """
    PostgreSQL authoritative policy repository reading active policies from `organizational_policies`.
    Fails closed by raising `PolicyRepositoryUnavailableError` whenever the database query fails.
    """

    def __init__(self, dsn: Optional[str] = None, connect_timeout: int = 3) -> None:
        self._dsn = dsn or self._build_dsn_from_env()
        self._connect_timeout = int(connect_timeout)

    @staticmethod
    def _build_dsn_from_env() -> str:
        explicit_url = os.environ.get("DATABASE_URL") or os.environ.get("APP_POLICY_POSTGRES_DSN")
        if explicit_url:
            return explicit_url
        host = os.environ.get("POSTGRES_HOST", "127.0.0.1")
        port = os.environ.get("POSTGRES_PORT", "5432")
        db = os.environ.get("POSTGRES_DB", "pulseroute")
        user = os.environ.get("POSTGRES_USER", "pulseroute")
        password = os.environ.get("POSTGRES_PASSWORD", "pulseroute_local_dev")
        return f"postgresql://{user}:{password}@{host}:{port}/{db}"

    def list_active_policies(self, now: Optional[datetime] = None) -> List[Dict[str, Any]]:
        try:
            import psycopg
        except Exception as exc:
            raise PolicyRepositoryUnavailableError(
                f"psycopg driver is unavailable for PostgreSQL policy store: {exc}"
            ) from exc

        try:
            with psycopg.connect(self._dsn, connect_timeout=self._connect_timeout) as conn:
                with conn.cursor() as cur:
                    cur.execute(
                        """
                        SELECT
                            policy_code,
                            source_document_code,
                            source_document_version,
                            original_rule,
                            title_en,
                            title_fa,
                            policy_type,
                            warehouse_codes_json,
                            action,
                            priority,
                            scope,
                            status,
                            policy_version,
                            effective_from,
                            effective_until
                        FROM organizational_policies
                        WHERE status = 'ACTIVE'
                          AND effective_from <= NOW()
                          AND (effective_until IS NULL OR effective_until > NOW())
                        ORDER BY policy_code ASC
                        """
                    )
                    rows = cur.fetchall()
        except Exception as exc:
            raise PolicyRepositoryUnavailableError(
                f"Authoritative policy repository query failed: {exc}"
            ) from exc

        policies: List[Dict[str, Any]] = []
        for row in rows:
            try:
                wh_codes = json.loads(row[7]) if row[7] else []
            except (TypeError, ValueError):
                wh_codes = []
            policies.append(
                {
                    "policy_code": row[0],
                    "source_document_code": row[1],
                    "source_document_version": row[2],
                    "original_rule": row[3],
                    "title_en": row[4],
                    "title_fa": row[5],
                    "policy_type": row[6],
                    "warehouse_codes": sorted({str(c).strip().upper() for c in wh_codes if str(c).strip()}),
                    "action": row[8],
                    "priority": row[9],
                    "scope": row[10],
                    "status": row[11],
                    "policy_version": int(row[12] or 1),
                    "effective_from": row[13].isoformat() if row[13] is not None else None,
                    "effective_until": row[14].isoformat() if row[14] is not None else None,
                }
            )
        return policies
