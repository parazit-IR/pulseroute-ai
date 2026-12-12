-- V2__pgvector_and_knowledge.sql
-- Organizational Knowledge Base (RAG) & Agent Trace Tables with pgvector

CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE knowledge_documents (
    id BIGSERIAL PRIMARY KEY,
    doc_code VARCHAR(64) NOT NULL UNIQUE,
    title_en VARCHAR(200) NOT NULL,
    title_fa VARCHAR(200) NOT NULL,
    category VARCHAR(64) NOT NULL,
    language VARCHAR(24) NOT NULL, -- bilingual | fa | en
    doc_version VARCHAR(24) NOT NULL DEFAULT '1.0',
    allowed_roles VARCHAR(200) NOT NULL DEFAULT 'ADMIN,LOGISTICS_MANAGER,WAREHOUSE_OPERATOR,ANALYST,AUDITOR',
    is_synthetic BOOLEAN NOT NULL DEFAULT TRUE CHECK (is_synthetic = TRUE),
    raw_content TEXT NOT NULL,
    chunk_count INTEGER NOT NULL DEFAULT 0,
    indexed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE knowledge_chunks (
    id BIGSERIAL PRIMARY KEY,
    doc_code VARCHAR(64) NOT NULL REFERENCES knowledge_documents(doc_code) ON DELETE CASCADE,
    chunk_index INTEGER NOT NULL,
    doc_version VARCHAR(24) NOT NULL,
    language VARCHAR(24) NOT NULL,
    allowed_roles VARCHAR(200) NOT NULL,
    chunk_text TEXT NOT NULL,
    embedding vector(256),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (doc_code, chunk_index)
);

CREATE TABLE agent_execution_traces (
    id BIGSERIAL PRIMARY KEY,
    trace_id VARCHAR(64) NOT NULL UNIQUE,
    correlation_id VARCHAR(64) NOT NULL,
    actor_username VARCHAR(64) NOT NULL,
    actor_role VARCHAR(40) NOT NULL,
    operating_profile VARCHAR(24) NOT NULL,
    llm_provider VARCHAR(32) NOT NULL,
    llm_model VARCHAR(64) NOT NULL,
    is_deterministic_mock BOOLEAN NOT NULL,
    question TEXT NOT NULL,
    detected_intent VARCHAR(64) NOT NULL,
    tool_calls_json TEXT NOT NULL,
    citations_json TEXT NOT NULL,
    fact_validation_passed BOOLEAN NOT NULL,
    response_text TEXT NOT NULL,
    duration_ms BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
