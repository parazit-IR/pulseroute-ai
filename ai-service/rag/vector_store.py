"""
Vector Store Providers for PulseRoute AI RAG:
- InMemoryVectorStoreProvider: fast cosine-similarity store with role-based access filtering.
- PgVectorStoreProvider: PostgreSQL + pgvector persistence against `knowledge_documents` and
  `knowledge_chunks` with automatic dimension adaptation and graceful fallback to in-memory
  when PostgreSQL is unavailable (e.g., offline unit tests).
"""
from __future__ import annotations

import logging
import math
import os
from typing import Any, Dict, List, Optional

from providers.ports import ProviderMetadata, VectorStoreProvider

logger = logging.getLogger(__name__)


def _cosine_similarity(a: List[float], b: List[float]) -> float:
    n = min(len(a), len(b))
    if n == 0:
        return 0.0
    dot = sum(a[i] * b[i] for i in range(n))
    na = math.sqrt(sum(a[i] * a[i] for i in range(n)))
    nb = math.sqrt(sum(b[i] * b[i] for i in range(n)))
    if na <= 1e-12 or nb <= 1e-12:
        return 0.0
    return dot / (na * nb)


def _adapt_vector_dimension(vec: List[float], target_dim: int) -> List[float]:
    """Fold/project vector deterministically to target_dim (e.g. 384 -> 256 for pgvector column) and L2-normalize."""
    if len(vec) == target_dim:
        return vec
    out = [0.0] * target_dim
    for idx, val in enumerate(vec):
        out[idx % target_dim] += val
    norm = math.sqrt(sum(v * v for v in out))
    if norm <= 1e-12:
        out[0] = 1.0
        return out
    return [v / norm for v in out]


def _role_allowed(allowed_roles: List[str], user_role: str) -> bool:
    if not allowed_roles:
        return True
    role_upper = (user_role or "ANALYST").strip().upper()
    if role_upper == "ADMIN":
        return True
    normalized = {r.strip().upper() for r in allowed_roles if r.strip()}
    return role_upper in normalized or "ALL" in normalized


def _to_cited_policy_chunk(chunk: Dict[str, Any], score: float) -> Dict[str, Any]:
    snippet_raw = str(chunk.get("chunk_text", "")).strip()
    snippet = snippet_raw if len(snippet_raw) <= 420 else snippet_raw[:417].rstrip() + "..."
    return {
        "doc_code": str(chunk["doc_code"]),
        "title": str(chunk.get("title", chunk["doc_code"])),
        "language": str(chunk.get("language", "bilingual")),
        "version": str(chunk.get("version", "1.0")),
        "snippet": snippet,
        "score": round(float(score), 4),
    }


class InMemoryVectorStoreProvider(VectorStoreProvider):
    """In-memory cosine similarity vector store with role-based access filtering."""

    def __init__(self) -> None:
        self._chunks_by_doc: Dict[str, List[Dict[str, Any]]] = {}

    def upsert_chunks(self, doc_code: str, chunks: List[Dict[str, Any]]) -> int:
        self._chunks_by_doc[doc_code] = list(chunks)
        return len(chunks)

    def search(
        self,
        query_embedding: List[float],
        user_role: str,
        top_k: int = 4,
    ) -> List[Dict[str, Any]]:
        scored: List[tuple[float, Dict[str, Any]]] = []
        for doc_chunks in self._chunks_by_doc.values():
            for ch in doc_chunks:
                allowed = ch.get("allowed_roles", [])
                if isinstance(allowed, str):
                    allowed = [r.strip() for r in allowed.split(",") if r.strip()]
                if not _role_allowed(allowed, user_role):
                    continue
                emb = ch.get("embedding", [])
                score = _cosine_similarity(query_embedding, emb)
                scored.append((score, ch))

        scored.sort(key=lambda pair: (-pair[0], pair[1].get("doc_code", ""), pair[1].get("chunk_index", 0)))
        return [_to_cited_policy_chunk(ch, score) for score, ch in scored[: max(1, int(top_k))]]

    def clear_all(self) -> None:
        self._chunks_by_doc.clear()

    def document_codes(self) -> List[str]:
        return sorted(self._chunks_by_doc.keys())

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(
            name="in_memory",
            category="vector_store",
            is_deterministic_mock=False,
            requires_network=False,
            version="1.0.0",
        )


class PgVectorStoreProvider(VectorStoreProvider):
    """
    PostgreSQL + pgvector store against `knowledge_documents` and `knowledge_chunks`.
    Cleanly falls back to an internal InMemoryVectorStoreProvider when PostgreSQL is unreachable.
    """

    def __init__(
        self,
        dsn: Optional[str] = None,
        db_vector_dim: int = 256,
    ) -> None:
        self._dsn = dsn or self._build_dsn_from_env()
        self._db_vector_dim = int(db_vector_dim)
        self._fallback = InMemoryVectorStoreProvider()
        self._db_available: Optional[bool] = None

    @staticmethod
    def _build_dsn_from_env() -> str:
        host = os.environ.get("POSTGRES_HOST", "127.0.0.1")
        port = os.environ.get("POSTGRES_PORT", "5432")
        db = os.environ.get("POSTGRES_DB", "pulseroute")
        user = os.environ.get("POSTGRES_USER", "pulseroute")
        password = os.environ.get("POSTGRES_PASSWORD", "pulseroute_local_dev")
        return f"postgresql://{user}:{password}@{host}:{port}/{db}"

    def _connect(self):
        import psycopg

        conn = psycopg.connect(self._dsn, connect_timeout=2)
        return conn

    def _format_pgvector(self, vec: List[float]) -> str:
        adapted = _adapt_vector_dimension(vec, self._db_vector_dim)
        return "[" + ",".join(f"{v:.6f}" for v in adapted) + "]"

    def upsert_chunks(self, doc_code: str, chunks: List[Dict[str, Any]]) -> int:
        # Always mirror in fallback so retrieval stays resilient if DB drops
        self._fallback.upsert_chunks(doc_code, chunks)
        if not chunks:
            return 0
        try:
            with self._connect() as conn:
                with conn.cursor() as cur:
                    first = chunks[0]
                    title_en = str(first.get("title_en") or first.get("title") or doc_code)[:200]
                    title_fa = str(first.get("title_fa") or title_en)[:200]
                    category = str(first.get("category", "GENERAL"))[:64]
                    language = str(first.get("language", "bilingual"))[:24]
                    version = str(first.get("version", "1.0"))[:24]
                    allowed_list = first.get("allowed_roles", [])
                    allowed_csv = (
                        ",".join(allowed_list) if isinstance(allowed_list, list) else str(allowed_list)
                    )[:200]
                    raw_content = "\n\n".join(str(c.get("chunk_text", "")) for c in chunks)

                    cur.execute(
                        """
                        INSERT INTO knowledge_documents
                            (doc_code, title_en, title_fa, category, language, doc_version,
                             allowed_roles, is_synthetic, raw_content, chunk_count, indexed_at)
                        VALUES (%s, %s, %s, %s, %s, %s, %s, TRUE, %s, %s, NOW())
                        ON CONFLICT (doc_code) DO UPDATE SET
                            title_en = EXCLUDED.title_en,
                            title_fa = EXCLUDED.title_fa,
                            category = EXCLUDED.category,
                            language = EXCLUDED.language,
                            doc_version = EXCLUDED.doc_version,
                            allowed_roles = EXCLUDED.allowed_roles,
                            raw_content = EXCLUDED.raw_content,
                            chunk_count = EXCLUDED.chunk_count,
                            indexed_at = NOW()
                        """,
                        (doc_code, title_en, title_fa, category, language, version, allowed_csv, raw_content, len(chunks)),
                    )
                    cur.execute("DELETE FROM knowledge_chunks WHERE doc_code = %s", (doc_code,))
                    for idx, ch in enumerate(chunks):
                        vec_literal = self._format_pgvector(ch["embedding"])
                        cur.execute(
                            """
                            INSERT INTO knowledge_chunks
                                (doc_code, chunk_index, doc_version, language, allowed_roles, chunk_text, embedding)
                            VALUES (%s, %s, %s, %s, %s, %s, %s::vector)
                            """,
                            (
                                doc_code,
                                int(ch.get("chunk_index", idx)),
                                version,
                                language,
                                allowed_csv,
                                str(ch.get("chunk_text", "")),
                                vec_literal,
                            ),
                        )
                conn.commit()
            self._db_available = True
        except Exception as exc:
            logger.debug("PgVectorStoreProvider upsert fallback to in-memory (%s)", exc)
            self._db_available = False
        return len(chunks)

    def search(
        self,
        query_embedding: List[float],
        user_role: str,
        top_k: int = 4,
    ) -> List[Dict[str, Any]]:
        if self._db_available is False:
            return self._fallback.search(query_embedding, user_role=user_role, top_k=top_k)

        try:
            vec_literal = self._format_pgvector(query_embedding)
            role_upper = (user_role or "ANALYST").strip().upper()
            with self._connect() as conn:
                with conn.cursor() as cur:
                    cur.execute(
                        """
                        SELECT
                            c.doc_code,
                            d.title_en,
                            c.language,
                            c.doc_version,
                            c.allowed_roles,
                            c.chunk_text,
                            1.0 - (c.embedding <=> %s::vector) AS similarity
                        FROM knowledge_chunks c
                        JOIN knowledge_documents d ON d.doc_code = c.doc_code
                        ORDER BY c.embedding <=> %s::vector ASC
                        LIMIT %s
                        """,
                        (vec_literal, vec_literal, max(10, int(top_k) * 4)),
                    )
                    rows = cur.fetchall()
            self._db_available = True
            results: List[Dict[str, Any]] = []
            for row in rows:
                doc_code, title_en, language, version, allowed_csv, chunk_text, sim = row
                allowed_list = [r.strip() for r in str(allowed_csv or "").split(",") if r.strip()]
                if not _role_allowed(allowed_list, role_upper):
                    continue
                results.append(
                    _to_cited_policy_chunk(
                        {
                            "doc_code": doc_code,
                            "title": title_en,
                            "language": language,
                            "version": version,
                            "chunk_text": chunk_text,
                        },
                        float(sim or 0.0),
                    )
                )
                if len(results) >= int(top_k):
                    break
            if results:
                return results
        except Exception as exc:
            logger.debug("PgVectorStoreProvider search fallback to in-memory (%s)", exc)
            self._db_available = False

        return self._fallback.search(query_embedding, user_role=user_role, top_k=top_k)

    def clear_all(self) -> None:
        self._fallback.clear_all()
        try:
            with self._connect() as conn:
                with conn.cursor() as cur:
                    cur.execute("DELETE FROM knowledge_chunks")
                    cur.execute("DELETE FROM knowledge_documents")
                conn.commit()
        except Exception as exc:
            logger.debug("PgVectorStoreProvider clear_all skipped DB (%s)", exc)

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(
            name="pgvector",
            category="vector_store",
            is_deterministic_mock=False,
            requires_network=False,
            version="1.0.0",
        )
