-- V3__organizational_policy_engine.sql
-- Authoritative Organizational Policy Engine, Versioning, Epoch Fence & Enforcement Metadata

CREATE TABLE IF NOT EXISTS organizational_policies (
    id BIGSERIAL PRIMARY KEY,
    policy_code VARCHAR(64) NOT NULL UNIQUE,
    source_document_code VARCHAR(64),
    source_document_version VARCHAR(32),
    original_rule TEXT NOT NULL,
    title_en VARCHAR(255) NOT NULL,
    title_fa VARCHAR(255),
    policy_type VARCHAR(64) NOT NULL,
    warehouse_codes_json TEXT NOT NULL,
    action VARCHAR(32) NOT NULL,
    priority VARCHAR(32) NOT NULL,
    scope VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL,
    policy_version INT NOT NULL DEFAULT 1,
    effective_from TIMESTAMPTZ NOT NULL,
    effective_until TIMESTAMPTZ,
    created_by VARCHAR(100) NOT NULL,
    approved_by VARCHAR(100),
    approved_at TIMESTAMPTZ,
    activated_by VARCHAR(100),
    activated_at TIMESTAMPTZ,
    deactivated_by VARCHAR(100),
    deactivated_at TIMESTAMPTZ,
    deactivation_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS organizational_policy_versions (
    id BIGSERIAL PRIMARY KEY,
    policy_code VARCHAR(64) NOT NULL,
    policy_version INT NOT NULL,
    status VARCHAR(32) NOT NULL,
    snapshot_json TEXT NOT NULL,
    change_action VARCHAR(64) NOT NULL,
    changed_by VARCHAR(100) NOT NULL,
    comment TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS policy_epoch_fence (
    id INT PRIMARY KEY,
    policy_epoch BIGINT NOT NULL DEFAULT 1,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

INSERT INTO policy_epoch_fence (id, policy_epoch, updated_at)
VALUES (1, 1, CURRENT_TIMESTAMP)
ON CONFLICT (id) DO NOTHING;

ALTER TABLE recommendations
    ADD COLUMN IF NOT EXISTS policy_epoch_at_creation BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS applied_policies_json TEXT NOT NULL DEFAULT '[]',
    ADD COLUMN IF NOT EXISTS policy_invalidated BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS policy_invalidation_reason TEXT,
    ADD COLUMN IF NOT EXISTS unfulfilled_shortage_cartons INT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS feasibility_status VARCHAR(32) NOT NULL DEFAULT 'FEASIBLE';

ALTER TABLE optimization_scenarios
    ADD COLUMN IF NOT EXISTS blocked_warehouses_json TEXT NOT NULL DEFAULT '[]',
    ADD COLUMN IF NOT EXISTS applied_policies_json TEXT NOT NULL DEFAULT '[]',
    ADD COLUMN IF NOT EXISTS feasibility_status VARCHAR(32) NOT NULL DEFAULT 'FEASIBLE',
    ADD COLUMN IF NOT EXISTS explanation_en TEXT,
    ADD COLUMN IF NOT EXISTS explanation_fa TEXT;

CREATE INDEX IF NOT EXISTS idx_org_policies_policy_code ON organizational_policies(policy_code);
CREATE INDEX IF NOT EXISTS idx_org_policies_status ON organizational_policies(status);
CREATE INDEX IF NOT EXISTS idx_org_policies_source_doc ON organizational_policies(source_document_code);
CREATE INDEX IF NOT EXISTS idx_org_policy_versions_code ON organizational_policy_versions(policy_code);
