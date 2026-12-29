-- GrowthOS Sprint 8 Migration (V7): Consent-Based Broadcasts, Durable Dispatch & Workflow Automation
-- Composite (tenant_id, id) foreign keys enforce logical multi-tenancy inside PostgreSQL (NFR-001).
-- PostgreSQL-backed durable jobs use FOR UPDATE SKIP LOCKED for safe concurrent workers (NFR-004).
-- Existing V1–V6 migrations remain untouched.

ALTER TABLE message_templates
    ADD CONSTRAINT uq_message_templates_tenant_id UNIQUE (tenant_id, id);

CREATE TABLE audience_segments (
    id           UUID         PRIMARY KEY,
    tenant_id    UUID         NOT NULL REFERENCES tenants(id),
    name         VARCHAR(160) NOT NULL,
    description  VARCHAR(400),
    filters_json JSONB        NOT NULL DEFAULT '{}'::jsonb,
    created_by   UUID         NOT NULL REFERENCES users(id),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    archived_at  TIMESTAMPTZ,
    CONSTRAINT uq_audience_segments_tenant_id UNIQUE (tenant_id, id)
);

CREATE INDEX idx_audience_segments_tenant ON audience_segments (tenant_id, created_at DESC);

CREATE TABLE broadcast_campaigns (
    id                        UUID         PRIMARY KEY,
    tenant_id                 UUID         NOT NULL REFERENCES tenants(id),
    name                      VARCHAR(160) NOT NULL,
    description               VARCHAR(400),
    segment_id                UUID,
    channel_connection_id     UUID         NOT NULL,
    template_id               UUID         NOT NULL,
    template_params_json      JSONB        NOT NULL DEFAULT '{}'::jsonb,
    status                    VARCHAR(24)  NOT NULL DEFAULT 'DRAFT',
    max_recipients            INTEGER      NOT NULL DEFAULT 500,
    rate_limit_per_minute     INTEGER      NOT NULL DEFAULT 30,
    spending_limit_minor      BIGINT       NOT NULL DEFAULT 100000,
    estimated_recipient_count INTEGER      NOT NULL DEFAULT 0,
    estimated_cost_minor      BIGINT       NOT NULL DEFAULT 0,
    currency                  CHAR(3)      NOT NULL DEFAULT 'INR',
    scheduled_at              TIMESTAMPTZ,
    approval_snapshot_sha256  CHAR(64),
    approved_at               TIMESTAMPTZ,
    started_at                TIMESTAMPTZ,
    completed_at              TIMESTAMPTZ,
    created_by                UUID         NOT NULL REFERENCES users(id),
    created_at                TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at                TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_broadcast_campaigns_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT fk_bc_segment FOREIGN KEY (tenant_id, segment_id) REFERENCES audience_segments(tenant_id, id),
    CONSTRAINT fk_bc_channel FOREIGN KEY (tenant_id, channel_connection_id) REFERENCES channel_connections(tenant_id, id),
    CONSTRAINT fk_bc_template FOREIGN KEY (tenant_id, template_id) REFERENCES message_templates(tenant_id, id),
    CONSTRAINT chk_bc_status CHECK (status IN (
        'DRAFT', 'PENDING_APPROVAL', 'APPROVED', 'REJECTED',
        'SCHEDULED', 'RUNNING', 'PAUSED', 'COMPLETED', 'CANCELLED', 'FAILED'
    )),
    CONSTRAINT chk_bc_limits CHECK (
        max_recipients > 0 AND rate_limit_per_minute > 0 AND spending_limit_minor >= 0 AND estimated_cost_minor >= 0
    )
);

CREATE INDEX idx_bc_tenant_status ON broadcast_campaigns (tenant_id, status, created_at DESC);

CREATE TABLE broadcast_recipients (
    id                    UUID         PRIMARY KEY,
    tenant_id             UUID         NOT NULL REFERENCES tenants(id),
    campaign_id           UUID         NOT NULL,
    customer_id           UUID         NOT NULL,
    phone_normalized      VARCHAR(32),
    customer_name         VARCHAR(160),
    status                VARCHAR(36)  NOT NULL DEFAULT 'PENDING',
    skip_reason           VARCHAR(200),
    idempotency_key       VARCHAR(180) NOT NULL,
    message_id            UUID,
    provider_message_id   VARCHAR(160),
    estimated_cost_minor  BIGINT       NOT NULL DEFAULT 0,
    dispatched_at         TIMESTAMPTZ,
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_br_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_br_campaign_customer UNIQUE (tenant_id, campaign_id, customer_id),
    CONSTRAINT uq_br_tenant_idempotency UNIQUE (tenant_id, idempotency_key),
    CONSTRAINT fk_br_campaign FOREIGN KEY (tenant_id, campaign_id) REFERENCES broadcast_campaigns(tenant_id, id),
    CONSTRAINT fk_br_customer FOREIGN KEY (tenant_id, customer_id) REFERENCES customers(tenant_id, id),
    CONSTRAINT chk_br_status CHECK (status IN (
        'PENDING', 'QUEUED', 'SENT', 'DELIVERED', 'READ', 'FAILED',
        'SKIPPED_CONSENT_WITHDRAWN', 'SKIPPED_NO_PHONE', 'SKIPPED_LIMIT_EXCEEDED',
        'PENDING_RECONCILIATION', 'DEAD_LETTER', 'CANCELLED'
    ))
);

CREATE INDEX idx_br_campaign_status ON broadcast_recipients (tenant_id, campaign_id, status);

CREATE TABLE broadcast_approvals (
    id                 UUID         PRIMARY KEY,
    tenant_id          UUID         NOT NULL REFERENCES tenants(id),
    campaign_id        UUID         NOT NULL,
    snapshot_json      JSONB        NOT NULL,
    snapshot_sha256    CHAR(64)     NOT NULL,
    status             VARCHAR(24)  NOT NULL DEFAULT 'PENDING',
    requested_by       UUID         NOT NULL REFERENCES users(id),
    decided_by         UUID REFERENCES users(id),
    decision_note      VARCHAR(300),
    expires_at         TIMESTAMPTZ  NOT NULL,
    decided_at         TIMESTAMPTZ,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_ba_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT fk_ba_campaign FOREIGN KEY (tenant_id, campaign_id) REFERENCES broadcast_campaigns(tenant_id, id),
    CONSTRAINT chk_ba_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'INVALIDATED', 'EXPIRED'))
);

CREATE INDEX idx_ba_tenant_status ON broadcast_approvals (tenant_id, status, created_at DESC);

CREATE TABLE dispatch_jobs (
    id              UUID         PRIMARY KEY,
    tenant_id       UUID         NOT NULL REFERENCES tenants(id),
    campaign_id     UUID         NOT NULL,
    recipient_id    UUID         NOT NULL,
    idempotency_key VARCHAR(180) NOT NULL,
    status          VARCHAR(32)  NOT NULL DEFAULT 'PENDING',
    attempt_count   INTEGER      NOT NULL DEFAULT 0,
    max_attempts    INTEGER      NOT NULL DEFAULT 3,
    next_run_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    locked_by       VARCHAR(120),
    locked_at       TIMESTAMPTZ,
    last_error_code VARCHAR(64),
    last_error      VARCHAR(400),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_dj_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_dj_tenant_idempotency UNIQUE (tenant_id, idempotency_key),
    CONSTRAINT fk_dj_campaign FOREIGN KEY (tenant_id, campaign_id) REFERENCES broadcast_campaigns(tenant_id, id),
    CONSTRAINT fk_dj_recipient FOREIGN KEY (tenant_id, recipient_id) REFERENCES broadcast_recipients(tenant_id, id),
    CONSTRAINT chk_dj_status CHECK (status IN (
        'PENDING', 'PROCESSING', 'SUCCEEDED', 'RETRY_SCHEDULED',
        'SKIPPED', 'PENDING_RECONCILIATION', 'DEAD_LETTER', 'CANCELLED'
    )),
    CONSTRAINT chk_dj_attempts CHECK (attempt_count >= 0 AND max_attempts > 0)
);

CREATE INDEX idx_dj_claimable ON dispatch_jobs (status, next_run_at ASC);
CREATE INDEX idx_dj_tenant_campaign ON dispatch_jobs (tenant_id, campaign_id, status);

CREATE TABLE dispatch_attempts (
    id                  UUID         PRIMARY KEY,
    tenant_id           UUID         NOT NULL REFERENCES tenants(id),
    job_id              UUID         NOT NULL,
    attempt_number      INTEGER      NOT NULL,
    outcome             VARCHAR(32)  NOT NULL,
    provider_message_id VARCHAR(160),
    error_code          VARCHAR(64),
    error_message       VARCHAR(400),
    retryable           BOOLEAN      NOT NULL DEFAULT FALSE,
    latency_ms          BIGINT       NOT NULL DEFAULT 0,
    attempted_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_da_job FOREIGN KEY (tenant_id, job_id) REFERENCES dispatch_jobs(tenant_id, id)
);

CREATE INDEX idx_da_job ON dispatch_attempts (tenant_id, job_id, attempt_number ASC);

CREATE TABLE dead_letter_jobs (
    id              UUID         PRIMARY KEY,
    tenant_id       UUID         NOT NULL REFERENCES tenants(id),
    campaign_id     UUID         NOT NULL,
    job_id          UUID         NOT NULL,
    recipient_id    UUID         NOT NULL,
    reason_code     VARCHAR(64)  NOT NULL,
    error_summary   VARCHAR(400),
    attempt_count   INTEGER      NOT NULL,
    resolved        BOOLEAN      NOT NULL DEFAULT FALSE,
    resolved_by     UUID REFERENCES users(id),
    resolution_note VARCHAR(300),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    resolved_at     TIMESTAMPTZ,
    CONSTRAINT uq_dlj_job UNIQUE (tenant_id, job_id),
    CONSTRAINT fk_dlj_campaign FOREIGN KEY (tenant_id, campaign_id) REFERENCES broadcast_campaigns(tenant_id, id),
    CONSTRAINT fk_dlj_job FOREIGN KEY (tenant_id, job_id) REFERENCES dispatch_jobs(tenant_id, id),
    CONSTRAINT fk_dlj_recipient FOREIGN KEY (tenant_id, recipient_id) REFERENCES broadcast_recipients(tenant_id, id)
);

CREATE INDEX idx_dlj_tenant_resolved ON dead_letter_jobs (tenant_id, resolved, created_at DESC);

CREATE TABLE workflow_definitions (
    id              UUID         PRIMARY KEY,
    tenant_id       UUID         NOT NULL REFERENCES tenants(id),
    name            VARCHAR(160) NOT NULL,
    description     VARCHAR(400),
    trigger_event   VARCHAR(64)  NOT NULL,
    conditions_json JSONB        NOT NULL DEFAULT '{}'::jsonb,
    actions_json    JSONB        NOT NULL DEFAULT '[]'::jsonb,
    enabled         BOOLEAN      NOT NULL DEFAULT TRUE,
    created_by      UUID         NOT NULL REFERENCES users(id),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_wf_defs_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT chk_wf_trigger CHECK (trigger_event IN (
        'LEAD_CREATED', 'LEAD_STATUS_CHANGED',
        'BOOKING_CREATED', 'BOOKING_CONFIRMED', 'BOOKING_CANCELLED',
        'CONSENT_WITHDRAWN'
    ))
);

CREATE INDEX idx_wf_defs_tenant_trigger ON workflow_definitions (tenant_id, trigger_event, enabled);

CREATE TABLE workflow_executions (
    id            UUID         PRIMARY KEY,
    tenant_id     UUID         NOT NULL REFERENCES tenants(id),
    workflow_id   UUID         NOT NULL,
    trigger_event VARCHAR(64)  NOT NULL,
    source_ref    VARCHAR(160),
    status        VARCHAR(24)  NOT NULL,
    summary       VARCHAR(400),
    started_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    completed_at  TIMESTAMPTZ,
    CONSTRAINT uq_wf_exec_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT fk_wf_exec_def FOREIGN KEY (tenant_id, workflow_id) REFERENCES workflow_definitions(tenant_id, id),
    CONSTRAINT chk_wf_exec_status CHECK (status IN ('RUNNING', 'SUCCEEDED', 'AWAITING_APPROVAL', 'FAILED', 'SKIPPED'))
);

CREATE INDEX idx_wf_exec_tenant_started ON workflow_executions (tenant_id, started_at DESC);

CREATE TABLE workflow_steps (
    id            UUID         PRIMARY KEY,
    tenant_id     UUID         NOT NULL REFERENCES tenants(id),
    execution_id  UUID         NOT NULL,
    step_index    INTEGER      NOT NULL,
    action_type   VARCHAR(48)  NOT NULL,
    status        VARCHAR(24)  NOT NULL,
    details_json  JSONB        NOT NULL DEFAULT '{}'::jsonb,
    error_message VARCHAR(300),
    executed_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_wf_steps_exec FOREIGN KEY (tenant_id, execution_id) REFERENCES workflow_executions(tenant_id, id),
    CONSTRAINT chk_wf_action_type CHECK (action_type IN (
        'CREATE_TASK', 'RECORD_ACTIVITY', 'PREPARE_MESSAGE',
        'REQUEST_APPROVAL', 'SCHEDULE_NOTIFICATION'
    ))
);

CREATE INDEX idx_wf_steps_exec ON workflow_steps (tenant_id, execution_id, step_index ASC);
