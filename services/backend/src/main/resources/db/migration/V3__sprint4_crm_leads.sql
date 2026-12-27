-- GrowthOS Sprint 4 Migration (V3): CRM & Lead Management
-- Enforces composite (tenant_id, id) foreign keys so cross-tenant references are impossible at the DB level.
-- Existing V1 and V2 migrations remain untouched.

CREATE TABLE customers (
    id           UUID         PRIMARY KEY,
    tenant_id    UUID         NOT NULL REFERENCES tenants(id),
    first_name   VARCHAR(100) NOT NULL,
    last_name    VARCHAR(100),
    email        VARCHAR(255),
    phone        VARCHAR(32),
    company_name VARCHAR(160),
    source       VARCHAR(80),
    status       VARCHAR(24)  NOT NULL DEFAULT 'ACTIVE',
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    archived_at  TIMESTAMPTZ,
    CONSTRAINT uq_customers_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT chk_customers_status CHECK (status IN ('ACTIVE', 'ARCHIVED')),
    CONSTRAINT chk_customers_archive_sync CHECK (
        (status = 'ARCHIVED' AND archived_at IS NOT NULL)
        OR (status = 'ACTIVE' AND archived_at IS NULL)
    )
);

CREATE UNIQUE INDEX uq_customers_tenant_email_active
    ON customers (tenant_id, LOWER(email))
    WHERE email IS NOT NULL AND archived_at IS NULL;

CREATE UNIQUE INDEX uq_customers_tenant_phone_active
    ON customers (tenant_id, phone)
    WHERE phone IS NOT NULL AND archived_at IS NULL;

CREATE INDEX idx_customers_tenant_status_created
    ON customers (tenant_id, status, created_at DESC);

CREATE TABLE leads (
    id              UUID           PRIMARY KEY,
    tenant_id       UUID           NOT NULL REFERENCES tenants(id),
    customer_id     UUID,
    title           VARCHAR(200)   NOT NULL,
    description     TEXT,
    status          VARCHAR(24)    NOT NULL DEFAULT 'NEW',
    source          VARCHAR(80),
    estimated_value NUMERIC(14, 2),
    currency        CHAR(3)        NOT NULL DEFAULT 'INR',
    assigned_to     UUID REFERENCES users(id),
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    closed_at       TIMESTAMPTZ,
    CONSTRAINT uq_leads_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT fk_leads_tenant_customer FOREIGN KEY (tenant_id, customer_id) REFERENCES customers(tenant_id, id),
    CONSTRAINT chk_leads_status CHECK (status IN ('NEW', 'CONTACTED', 'QUALIFIED', 'PROPOSAL', 'WON', 'LOST')),
    CONSTRAINT chk_leads_estimated_value CHECK (estimated_value IS NULL OR estimated_value >= 0),
    CONSTRAINT chk_leads_closed_sync CHECK (
        (status IN ('WON', 'LOST') AND closed_at IS NOT NULL)
        OR (status NOT IN ('WON', 'LOST') AND closed_at IS NULL)
    )
);

CREATE INDEX idx_leads_tenant_status_created
    ON leads (tenant_id, status, created_at DESC);

CREATE INDEX idx_leads_tenant_assignee
    ON leads (tenant_id, assigned_to);

CREATE INDEX idx_leads_tenant_customer
    ON leads (tenant_id, customer_id);

CREATE INDEX idx_leads_tenant_source
    ON leads (tenant_id, source);

CREATE TABLE customer_notes (
    id             UUID        PRIMARY KEY,
    tenant_id      UUID        NOT NULL REFERENCES tenants(id),
    customer_id    UUID        NOT NULL,
    author_user_id UUID        NOT NULL REFERENCES users(id),
    body           TEXT        NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    archived_at    TIMESTAMPTZ,
    CONSTRAINT fk_customer_notes_tenant_customer FOREIGN KEY (tenant_id, customer_id) REFERENCES customers(tenant_id, id)
);

CREATE INDEX idx_customer_notes_tenant_customer_created
    ON customer_notes (tenant_id, customer_id, created_at DESC);

CREATE TABLE lead_activities (
    id             UUID         PRIMARY KEY,
    tenant_id      UUID         NOT NULL REFERENCES tenants(id),
    lead_id        UUID         NOT NULL,
    activity_type  VARCHAR(48)  NOT NULL,
    actor_user_id  UUID         NOT NULL REFERENCES users(id),
    summary        VARCHAR(300) NOT NULL,
    previous_value VARCHAR(120),
    new_value      VARCHAR(120),
    metadata_json  JSONB        NOT NULL DEFAULT '{}'::jsonb,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_lead_activities_tenant_lead FOREIGN KEY (tenant_id, lead_id) REFERENCES leads(tenant_id, id),
    CONSTRAINT chk_lead_activities_type CHECK (
        activity_type IN ('LEAD_CREATED', 'LEAD_UPDATED', 'STATUS_CHANGED', 'ASSIGNEE_CHANGED', 'LEAD_CLOSED')
    )
);

CREATE INDEX idx_lead_activities_tenant_lead_created
    ON lead_activities (tenant_id, lead_id, created_at DESC);

CREATE TABLE lead_assignment_history (
    id                   UUID        PRIMARY KEY,
    tenant_id            UUID        NOT NULL REFERENCES tenants(id),
    lead_id              UUID        NOT NULL,
    previous_assignee_id UUID REFERENCES users(id),
    new_assignee_id      UUID REFERENCES users(id),
    assigned_by_user_id  UUID        NOT NULL REFERENCES users(id),
    created_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_lead_assignments_tenant_lead FOREIGN KEY (tenant_id, lead_id) REFERENCES leads(tenant_id, id)
);

CREATE INDEX idx_lead_assignments_tenant_lead_created
    ON lead_assignment_history (tenant_id, lead_id, created_at DESC);
