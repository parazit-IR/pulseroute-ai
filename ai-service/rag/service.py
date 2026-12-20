"""
RAG Service for PulseRoute AI Organizational Knowledge Base.
Supports chunked ingestion, role-filtered semantic retrieval, and default synthetic policy reindexing.
"""
from __future__ import annotations

from typing import Any, Dict, List, Optional

from providers.ports import EmbeddingProvider, VectorStoreProvider

from .embeddings import LocalMultilingualEmbeddingProvider
from .policies import ALL_DEFAULT_SYNTHETIC_POLICIES
from .vector_store import InMemoryVectorStoreProvider


def chunk_policy_text(content: str, max_chars: int = 520, overlap_chars: int = 80) -> List[str]:
    """Paragraph-aware chunking with character overlap for bilingual Persian/English policies."""
    paragraphs = [p.strip() for p in (content or "").split("\n\n") if p.strip()]
    if not paragraphs:
        return []

    chunks: List[str] = []
    current = ""
    for para in paragraphs:
        if not current:
            current = para
        elif len(current) + len(para) + 2 <= max_chars:
            current = f"{current}\n\n{para}"
        else:
            chunks.append(current)
            tail = current[-overlap_chars:].strip() if overlap_chars > 0 and len(current) > overlap_chars else ""
            current = f"{tail}\n{para}".strip() if tail else para

    if current:
        chunks.append(current)
    return chunks


class RagService:
    """High-level RAG orchestration service over pluggable EmbeddingProvider & VectorStoreProvider."""

    def __init__(
        self,
        embedding_provider: Optional[EmbeddingProvider] = None,
        vector_store: Optional[VectorStoreProvider] = None,
        auto_index_defaults: bool = True,
    ) -> None:
        self.embedding_provider: EmbeddingProvider = embedding_provider or LocalMultilingualEmbeddingProvider()
        self.vector_store: VectorStoreProvider = vector_store or InMemoryVectorStoreProvider()
        self._indexed_docs: Dict[str, Dict[str, Any]] = {}
        self._custom_docs: Dict[str, Dict[str, Any]] = {}
        if auto_index_defaults:
            self.reindex_default_policies()

    def set_providers(
        self,
        embedding_provider: Optional[EmbeddingProvider] = None,
        vector_store: Optional[VectorStoreProvider] = None,
        reindex: bool = True,
    ) -> None:
        if embedding_provider is not None:
            self.embedding_provider = embedding_provider
        if vector_store is not None:
            self.vector_store = vector_store
        if reindex:
            self.reindex_default_policies()

    def ingest(
        self,
        doc_code: str,
        title: str,
        content: str,
        language: str = "bilingual",
        category: str = "OPERATIONS",
        version: str = "1.0",
        allowed_roles: Optional[List[str]] = None,
        is_synthetic: bool = True,
        title_fa: Optional[str] = None,
        _is_custom: bool = True,
    ) -> Dict[str, Any]:
        if not is_synthetic:
            raise ValueError("PulseRoute AI knowledge base only accepts synthetic policies (is_synthetic=True).")

        roles = list(allowed_roles) if allowed_roles else [
            "ADMIN",
            "LOGISTICS_MANAGER",
            "WAREHOUSE_OPERATOR",
            "ANALYST",
            "AUDITOR",
        ]
        if _is_custom:
            self._custom_docs[doc_code] = {
                "doc_code": doc_code,
                "title": title,
                "title_fa": title_fa,
                "content": content,
                "language": language,
                "category": category,
                "version": version,
                "allowed_roles": roles,
                "is_synthetic": True,
            }
        text_chunks = chunk_policy_text(content)
        if not text_chunks:
            text_chunks = [title]

        embed_inputs = [f"{doc_code} {title} {title_fa or ''} {category}\n{chunk}" for chunk in text_chunks]
        embeddings = self.embedding_provider.embed_texts(embed_inputs)

        chunk_records: List[Dict[str, Any]] = []
        for idx, (chunk_text, emb) in enumerate(zip(text_chunks, embeddings)):
            chunk_records.append(
                {
                    "doc_code": doc_code,
                    "chunk_index": idx,
                    "title": title,
                    "title_en": title,
                    "title_fa": title_fa or title,
                    "category": category,
                    "language": language,
                    "version": version,
                    "allowed_roles": roles,
                    "is_synthetic": True,
                    "chunk_text": chunk_text,
                    "embedding": emb,
                }
            )

        upserted = self.vector_store.upsert_chunks(doc_code, chunk_records)
        doc_summary = {
            "doc_code": doc_code,
            "title": title,
            "language": language,
            "category": category,
            "version": version,
            "allowed_roles": roles,
            "chunk_count": upserted,
            "is_synthetic": True,
            "embedding_provider": self.embedding_provider.metadata().name,
            "vector_store_provider": self.vector_store.metadata().name,
        }
        self._indexed_docs[doc_code] = doc_summary
        return doc_summary

    def retrieve(
        self,
        query: str,
        user_role: str = "LOGISTICS_MANAGER",
        top_k: int = 4,
    ) -> Dict[str, Any]:
        query_emb = self.embedding_provider.embed_texts([query])[0]
        chunks = self.vector_store.search(
            query_embedding=query_emb,
            user_role=user_role,
            top_k=max(1, int(top_k)),
        )
        return {
            "embedding_provider": self.embedding_provider.metadata().name,
            "vector_store_provider": self.vector_store.metadata().name,
            "chunks": chunks,
        }

    def reindex_default_policies(self) -> Dict[str, Any]:
        self.vector_store.clear_all()
        self._indexed_docs.clear()
        total_chunks = 0
        for pol in ALL_DEFAULT_SYNTHETIC_POLICIES:
            res = self.ingest(
                doc_code=pol["doc_code"],
                title=pol["title"],
                title_fa=pol.get("title_fa"),
                content=pol["content"],
                language=pol["language"],
                category=pol["category"],
                version=pol["version"],
                allowed_roles=pol["allowed_roles"],
                is_synthetic=pol["is_synthetic"],
                _is_custom=False,
            )
            total_chunks += int(res["chunk_count"])
        for custom in list(self._custom_docs.values()):
            res = self.ingest(
                doc_code=custom["doc_code"],
                title=custom["title"],
                title_fa=custom.get("title_fa"),
                content=custom["content"],
                language=custom["language"],
                category=custom["category"],
                version=custom["version"],
                allowed_roles=custom["allowed_roles"],
                is_synthetic=custom["is_synthetic"],
                _is_custom=False,
            )
            total_chunks += int(res["chunk_count"])
        return {
            "documents_indexed": len(self._indexed_docs),
            "chunks_indexed": total_chunks,
            "embedding_provider": self.embedding_provider.metadata().name,
            "vector_store_provider": self.vector_store.metadata().name,
        }

    def list_indexed_documents(self) -> List[Dict[str, Any]]:
        return list(self._indexed_docs.values())
