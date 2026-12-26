-- GrowthOS Sprint 3 Migration (V2)
-- Extends V1 baseline with onboarding tracking, login metadata, lookup indexes, and status checks.

ALTER TABLE tenants
    ADD COLUMN IF NOT EXISTS onboarding_completed BOOLEAN     NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS business_category    VARCHAR(80);

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS failed_login_attempts INTEGER     NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS last_login_at         TIMESTAMPTZ;

CREATE INDEX IF NOT EXISTS idx_memberships_user_status ON memberships (user_id, status);

ALTER TABLE tenants
    ADD CONSTRAINT chk_tenants_status CHECK (status IN ('ACTIVE', 'SUSPENDED'));

ALTER TABLE memberships
    ADD CONSTRAINT chk_memberships_status CHECK (status IN ('ACTIVE', 'REVOKED'));
