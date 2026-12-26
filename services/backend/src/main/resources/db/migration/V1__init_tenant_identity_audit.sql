-- GrowthOS Sprint 2 Baseline Schema (V1)
-- Enforces logical multi-tenancy (tenant_id + composite keys) and immutable audit logging (NFR-001, NFR-008).

CREATE TABLE tenants (
    id                UUID PRIMARY KEY,
    slug              VARCHAR(80)  NOT NULL UNIQUE,
    name              VARCHAR(160) NOT NULL,
    status            VARCHAR(32)  NOT NULL DEFAULT 'ACTIVE',
    default_timezone  VARCHAR(64)  NOT NULL DEFAULT 'Asia/Kolkata',
    default_currency  CHAR(3)      NOT NULL DEFAULT 'INR',
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE branches (
    id         UUID PRIMARY KEY,
    tenant_id  UUID         NOT NULL REFERENCES tenants(id),
    name       VARCHAR(160) NOT NULL,
    code       VARCHAR(40)  NOT NULL,
    timezone   VARCHAR(64)  NOT NULL DEFAULT 'Asia/Kolkata',
    phone      VARCHAR(24),
    is_active  BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_branches_tenant_id   UNIQUE (tenant_id, id),
    CONSTRAINT uq_branches_tenant_code UNIQUE (tenant_id, code)
);

CREATE TABLE users (
    id               UUID PRIMARY KEY,
    email            VARCHAR(255) NOT NULL UNIQUE,
    full_name        VARCHAR(160) NOT NULL,
    external_subject VARCHAR(255),
    password_hash    VARCHAR(255),
    status           VARCHAR(32)  NOT NULL DEFAULT 'ACTIVE',
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE memberships (
    id                UUID PRIMARY KEY,
    tenant_id         UUID        NOT NULL REFERENCES tenants(id),
    user_id           UUID        NOT NULL REFERENCES users(id),
    role_code         VARCHAR(48) NOT NULL,
    branch_scope_json JSONB       NOT NULL DEFAULT '["ALL"]'::jsonb,
    status            VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_memberships_tenant_user UNIQUE (tenant_id, user_id)
);

CREATE TABLE audit_logs (
    id            UUID PRIMARY KEY,
    tenant_id     UUID REFERENCES tenants(id),
    actor_type    VARCHAR(24)  NOT NULL,
    actor_id      VARCHAR(128) NOT NULL,
    action        VARCHAR(120) NOT NULL,
    resource_type VARCHAR(80)  NOT NULL,
    resource_id   VARCHAR(128),
    metadata_json JSONB        NOT NULL DEFAULT '{}'::jsonb,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_audit_logs_tenant_created ON audit_logs (tenant_id, created_at DESC);
