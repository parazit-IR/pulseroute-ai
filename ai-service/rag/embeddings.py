"""
Local Sovereign Multilingual Embedding Providers (Dimension = 384, Zero External Network Calls).
- LocalMultilingualEmbeddingProvider: deterministic bilingual Persian + English semantic
  keyword, word n-gram, and character n-gram hashing vectorization normalized to unit L2 norm.
- DeterministicTestEmbeddingProvider: lightweight deterministic test embedder (dimension = 384).
"""
from __future__ import annotations

import hashlib
import math
import re
from typing import Dict, List, Tuple

from providers.ports import EmbeddingProvider, ProviderMetadata

# Bilingual concept clusters so Persian queries match English policy sections and vice versa
BILINGUAL_CONCEPT_GROUPS: List[Tuple[str, ...]] = [
    ("mashhad", "msh", "مشهد", "خراسان"),
    ("semnan", "smn", "سمنان"),
    ("tehran", "thr", "thr-dc", "تهران"),
    ("isfahan", "isf", "اصفهان"),
    ("shiraz", "shz", "شیراز"),
    ("tabriz", "tbz", "تبریز"),
    ("shortage", "stockout", "deficit", "replenish", "replenishment", "کمبود", "اتمام", "موجودی", "تأمین", "تامین"),
    ("transfer", "redistribution", "redistribute", "emergency", "انتقال", "توزیع", "اضطراری", "بین‌انباری", "انبار"),
    ("safety", "buffer", "reserved", "transferable", "conservation", "اطمینان", "رزرو", "حداقل", "بقا"),
    ("approval", "human", "hitl", "manager", "duties", "authorize", "approve", "تأیید", "تایید", "انسانی", "مدیر", "تفکیک", "وظایف"),
    ("fleet", "vehicle", "truck", "route", "routing", "vrp", "cvrp", "dispatch", "ناوگان", "خودرو", "کامیون", "مسیر", "مسیریابی", "اعزام"),
    ("cold", "chilled", "frozen", "perishable", "dairy", "refrigerated", "fefo", "یخچالی", "سرد", "زنجیره", "فاسدشدنی", "لبنیات"),
    ("forecast", "demand", "lightgbm", "wape", "mae", "rmse", "degradation", "leakage", "پیش‌بینی", "پيش‌بيني", "تقاضا", "مدل", "افت"),
    ("anomaly", "fraud", "spike", "delay", "audit", "isolation", "ناهنجاری", "تقلب", "تأخیر", "تاخیر", "حسابرسی", "هزینه"),
    ("sovereign", "offline", "network", "security", "ollama", "on-premise", "proxy", "بومی", "آفلاین", "امنیت", "شبکه", "داخلی"),
    ("promotion", "seasonal", "nowruz", "ramadan", "surge", "multiplier", "فصلی", "نوروز", "رمضان", "کمپین", "اوج"),
    ("sla", "otif", "penalty", "tier", "customer", "priority", "خدمات", "جریمه", "مشتری", "اولویت", "فروشگاه"),
    ("cost", "toman", "savings", "optimal", "optimize", "تومان", "صرفه‌جویی", "بهینه", "بهینه‌سازی"),
    ("prohibit", "prohibited", "block", "blocked", "embargo", "forbidden", "outbound", "ممنوع", "ممنوعیت", "خارج نشود", "خروج کالا", "مسدود"),
]

TOKEN_RE = re.compile(r"[a-zA-Z0-9_\-]+|[\u0600-\u06FF]+")


def _normalize_persian_text(text: str) -> str:
    return (
        text.lower()
        .replace("ي", "ی")
        .replace("ك", "ک")
        .replace("\u200c", " ")
        .replace("آ", "ا")
    )


def _signed_hash_bucket(token: str, dim: int, salt: str = "") -> Tuple[int, float]:
    digest = hashlib.blake2b(f"{salt}:{token}".encode("utf-8"), digest_size=8).digest()
    val = int.from_bytes(digest, "little")
    idx = val % dim
    sign = 1.0 if ((val >> 32) & 1) == 0 else -1.0
    return idx, sign


def _l2_normalize(vec: List[float]) -> List[float]:
    norm = math.sqrt(sum(v * v for v in vec))
    if norm <= 1e-12:
        out = [0.0] * len(vec)
        if out:
            out[0] = 1.0
        return out
    return [v / norm for v in vec]


class LocalMultilingualEmbeddingProvider(EmbeddingProvider):
    """
    Fast, deterministic, 100% offline bilingual (Persian + English) embedding provider.
    Produces 384-dimensional unit vectors combining:
    - Cross-lingual concept channels (so Persian queries retrieve English/bilingual chunks and vice versa)
    - Word unigrams & bigrams
    - Character 3-grams & 4-grams for morphological robustness (especially Persian suffixes/prefixes)
    """

    def __init__(self, dim: int = 384) -> None:
        self._dim = int(dim)
        self._concept_lookup: Dict[str, int] = {}
        for group_idx, terms in enumerate(BILINGUAL_CONCEPT_GROUPS):
            for term in terms:
                self._concept_lookup[_normalize_persian_text(term)] = group_idx

    @property
    def dimension(self) -> int:
        return self._dim

    def _embed_single(self, text: str) -> List[float]:
        vec = [0.0] * self._dim
        norm_text = _normalize_persian_text(text or "")
        tokens = TOKEN_RE.findall(norm_text)

        # 1. Cross-lingual concept alignment (high weight in first 64 slots)
        concept_slots = min(64, self._dim)
        for key, g_idx in self._concept_lookup.items():
            if " " in key and key in norm_text:
                vec[g_idx % concept_slots] += 3.5
        for tok in tokens:
            group_idx = self._concept_lookup.get(tok)
            if group_idx is not None:
                vec[group_idx % concept_slots] += 3.5
            else:
                # Substring check for compound Persian/English domain words
                for key, g_idx in self._concept_lookup.items():
                    if len(key) >= 4 and key in tok:
                        vec[g_idx % concept_slots] += 2.0
                        break

        # 2. Word unigrams and bigrams
        for i, tok in enumerate(tokens):
            if len(tok) < 2:
                continue
            idx, sign = _signed_hash_bucket(tok, self._dim, salt="w1")
            vec[idx] += sign * 1.6
            if i + 1 < len(tokens):
                bigram = f"{tok}_{tokens[i + 1]}"
                b_idx, b_sign = _signed_hash_bucket(bigram, self._dim, salt="w2")
                vec[b_idx] += b_sign * 1.1

        # 3. Character 3-grams and 4-grams for morphological similarity
        for tok in tokens:
            if len(tok) < 3:
                continue
            padded = f"^{tok}$"
            for n in (3, 4):
                if len(padded) < n:
                    continue
                for start in range(len(padded) - n + 1):
                    gram = padded[start : start + n]
                    c_idx, c_sign = _signed_hash_bucket(gram, self._dim, salt=f"c{n}")
                    vec[c_idx] += c_sign * 0.45

        return _l2_normalize(vec)

    def embed_texts(self, texts: List[str]) -> List[List[float]]:
        return [self._embed_single(t) for t in texts]

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(
            name="local_multilingual",
            category="embedding",
            is_deterministic_mock=False,
            requires_network=False,
            version="1.0.0",
        )


class DeterministicTestEmbeddingProvider(LocalMultilingualEmbeddingProvider):
    """Deterministic test embedding provider (384-dim) marked as test mock for TEST profile."""

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(
            name="deterministic_test",
            category="embedding",
            is_deterministic_mock=True,
            requires_network=False,
            version="1.0.0",
        )
