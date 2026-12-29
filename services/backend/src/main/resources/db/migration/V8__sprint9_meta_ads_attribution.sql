-- GrowthOS Sprint 9 Migration (V8): Meta Advertising Integration, Attribution & Organic Social Foundation
-- Composite (tenant_id, id) foreign keys enforce logical multi-tenancy inside PostgreSQL (NFR-001).
-- Paid advertising stays strictly separated from organic social publishing drafts.
-- Existing V1–V7 migrations remain untouched.

CREATE TABLE ad_connections (
    id                     UUID         PRIMARY KEY,
    tenant_id              UUID         NOT NULL REFERENCES tenants(id),
    connection_key         VARCHAR(80)  NOT NULL,
    provider               VARCHAR(32)  NOT NULL,
    display_name           VARCHAR(160) NOT NULL,
    business_id            VARCHAR(80),
    api_version            VARCHAR(16)  NOT NULL DEFAULT 'v22.0',
    encrypted_access_token TEXT,
    encrypted_app_secret   TEXT,
    status                 VARCHAR(24)  NOT NULL DEFAULT 'ACTIVE',
    created_by             UUID         NOT NULL REFERENCES users(id),
    created_at             TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at             TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_ad_connections_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_ad_connections_tenant_key UNIQUE (tenant_id, connection_key),
    CONSTRAINT chk_ad_connections_provider CHECK (provider IN ('MOCK_META_ADS', 'META_CLOUD_ADS')),
    CONSTRAINT chk_ad_connections_status CHECK (status IN ('ACTIVE', 'PAUSED', 'DISCONNECTED'))
);

CREATE INDEX idx_ad_connections_tenant ON ad_connections (tenant_id, created_at DESC);

CREATE TABLE ad_accounts (
    id                   UUID         PRIMARY KEY,
    tenant_id            UUID         NOT NULL REFERENCES tenants(id),
    connection_id        UUID         NOT NULL,
    provider_account_id  VARCHAR(80)  NOT NULL,
    account_name         VARCHAR(160) NOT NULL,
    currency             CHAR(3)      NOT NULL DEFAULT 'INR',
    timezone             VARCHAR(64)  NOT NULL DEFAULT 'Asia/Kolkata',
    status               VARCHAR(24)  NOT NULL DEFAULT 'ACTIVE',
    daily_spend_cap_minor BIGINT      NOT NULL DEFAULT 500000,
    last_synced_at       TIMESTAMPTZ,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_ad_accounts_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_ad_accounts_conn_provider UNIQUE (tenant_id, connection_id, provider_account_id),
    CONSTRAINT fk_ad_accounts_conn FOREIGN KEY (tenant_id, connection_id) REFERENCES ad_connections(tenant_id, id),
    CONSTRAINT chk_ad_accounts_status CHECK (status IN ('ACTIVE', 'PAUSED', 'DISABLED')),
    CONSTRAINT chk_ad_accounts_cap CHECK (daily_spend_cap_minor >= 0)
);

CREATE INDEX idx_ad_accounts_tenant ON ad_accounts (tenant_id, created_at DESC);

CREATE TABLE ad_campaigns (
    id                       UUID         PRIMARY KEY,
    tenant_id                UUID         NOT NULL REFERENCES tenants(id),
    ad_account_id            UUID         NOT NULL,
    provider_campaign_id     VARCHAR(120),
    name                     VARCHAR(160) NOT NULL,
    objective                VARCHAR(48)  NOT NULL,
    status                   VARCHAR(24)  NOT NULL DEFAULT 'DRAFT',
    budget_type              VARCHAR(16)  NOT NULL DEFAULT 'DAILY',
    budget_minor             BIGINT       NOT NULL DEFAULT 0,
    currency                 CHAR(3)      NOT NULL DEFAULT 'INR',
    audience_json            JSONB        NOT NULL DEFAULT '{}'::jsonb,
    placements_json          JSONB        NOT NULL DEFAULT '[]'::jsonb,
    creative_headline        VARCHAR(200),
    creative_body            VARCHAR(1000),
    creative_cta             VARCHAR(48),
    destination_url          VARCHAR(500),
    start_at                 TIMESTAMPTZ,
    end_at                   TIMESTAMPTZ,
    approval_snapshot_sha256 CHAR(64),
    approved_at              TIMESTAMPTZ,
    activated_at             TIMESTAMPTZ,
    created_by               UUID         NOT NULL REFERENCES users(id),
    created_at               TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at               TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_ad_campaigns_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT fk_ad_campaigns_account FOREIGN KEY (tenant_id, ad_account_id) REFERENCES ad_accounts(tenant_id, id),
    CONSTRAINT chk_ad_campaigns_status CHECK (status IN (
        'DRAFT', 'PENDING_APPROVAL', 'APPROVED', 'PAUSED', 'ACTIVE',
        'COMPLETED', 'REJECTED', 'FAILED', 'CANCELLED'
    )),
    CONSTRAINT chk_ad_campaigns_budget_type CHECK (budget_type IN ('DAILY', 'LIFETIME')),
    CONSTRAINT chk_ad_campaigns_budget CHECK (budget_minor >= 0)
);

CREATE UNIQUE INDEX uq_ad_campaigns_provider
    ON ad_campaigns (tenant_id, ad_account_id, provider_campaign_id)
    WHERE provider_campaign_id IS NOT NULL;

CREATE INDEX idx_ad_campaigns_tenant_status ON ad_campaigns (tenant_id, status, created_at DESC);

CREATE TABLE ad_sets (
    id                 UUID         PRIMARY KEY,
    tenant_id          UUID         NOT NULL REFERENCES tenants(id),
    campaign_id        UUID         NOT NULL,
    provider_ad_set_id VARCHAR(120),
    name               VARCHAR(160) NOT NULL,
    audience_json      JSONB        NOT NULL DEFAULT '{}'::jsonb,
    placements_json    JSONB        NOT NULL DEFAULT '[]'::jsonb,
    budget_minor       BIGINT       NOT NULL DEFAULT 0,
    currency           CHAR(3)      NOT NULL DEFAULT 'INR',
    schedule_start_at  TIMESTAMPTZ,
    schedule_end_at    TIMESTAMPTZ,
    status             VARCHAR(24)  NOT NULL DEFAULT 'PAUSED',
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_ad_sets_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT fk_ad_sets_campaign FOREIGN KEY (tenant_id, campaign_id) REFERENCES ad_campaigns(tenant_id, id),
    CONSTRAINT chk_ad_sets_budget CHECK (budget_minor >= 0)
);

CREATE INDEX idx_ad_sets_campaign ON ad_sets (tenant_id, campaign_id);

CREATE TABLE ad_creatives (
    id                   UUID          PRIMARY KEY,
    tenant_id            UUID          NOT NULL REFERENCES tenants(id),
    campaign_id          UUID          NOT NULL,
    ad_set_id            UUID,
    provider_creative_id VARCHAR(120),
    name                 VARCHAR(160)  NOT NULL,
    headline             VARCHAR(200)  NOT NULL,
    primary_text         VARCHAR(1000) NOT NULL,
    call_to_action       VARCHAR(48)   NOT NULL DEFAULT 'SEND_WHATSAPP_MESSAGE',
    media_url            VARCHAR(500),
    destination_url      VARCHAR(500),
    created_at           TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_ad_creatives_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT fk_ad_creatives_campaign FOREIGN KEY (tenant_id, campaign_id) REFERENCES ad_campaigns(tenant_id, id),
    CONSTRAINT fk_ad_creatives_adset FOREIGN KEY (tenant_id, ad_set_id) REFERENCES ad_sets(tenant_id, id)
);

CREATE INDEX idx_ad_creatives_campaign ON ad_creatives (tenant_id, campaign_id);

CREATE TABLE ad_insights (
    id               UUID        PRIMARY KEY,
    tenant_id        UUID        NOT NULL REFERENCES tenants(id),
    campaign_id      UUID        NOT NULL,
    metric_date      DATE        NOT NULL,
    impressions      BIGINT      NOT NULL DEFAULT 0,
    clicks           BIGINT      NOT NULL DEFAULT 0,
    spend_minor      BIGINT      NOT NULL DEFAULT 0,
    currency         CHAR(3)     NOT NULL DEFAULT 'INR',
    provider_leads   BIGINT      NOT NULL DEFAULT 0,
    source_kind      VARCHAR(24) NOT NULL DEFAULT 'PROVIDER_REPORTED',
    synced_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_ad_insights_day UNIQUE (tenant_id, campaign_id, metric_date, source_kind),
    CONSTRAINT fk_ad_insights_campaign FOREIGN KEY (tenant_id, campaign_id) REFERENCES ad_campaigns(tenant_id, id),
    CONSTRAINT chk_ad_insights_non_neg CHECK (impressions >= 0 AND clicks >= 0 AND spend_minor >= 0 AND provider_leads >= 0),
    CONSTRAINT chk_ad_insights_source CHECK (source_kind IN ('PROVIDER_REPORTED', 'SIMULATED_MOCK'))
);

CREATE INDEX idx_ad_insights_campaign_date ON ad_insights (tenant_id, campaign_id, metric_date DESC);

CREATE TABLE ad_approvals (
    id              UUID         PRIMARY KEY,
    tenant_id       UUID         NOT NULL REFERENCES tenants(id),
    campaign_id     UUID         NOT NULL,
    action_type     VARCHAR(32)  NOT NULL,
    snapshot_json   JSONB        NOT NULL,
    snapshot_sha256 CHAR(64)     NOT NULL,
    status          VARCHAR(24)  NOT NULL DEFAULT 'PENDING',
    requested_by    UUID         NOT NULL REFERENCES users(id),
    decided_by      UUID REFERENCES users(id),
    decision_note   VARCHAR(300),
    expires_at      TIMESTAMPTZ  NOT NULL,
    decided_at      TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_ad_approvals_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT fk_ad_approvals_campaign FOREIGN KEY (tenant_id, campaign_id) REFERENCES ad_campaigns(tenant_id, id),
    CONSTRAINT chk_ad_approvals_action CHECK (action_type IN ('ACTIVATE_CAMPAIGN', 'BUDGET_CHANGE', 'AUDIENCE_CHANGE', 'CREATIVE_CHANGE')),
    CONSTRAINT chk_ad_approvals_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'INVALIDATED', 'EXPIRED'))
);

CREATE INDEX idx_ad_approvals_tenant_status ON ad_approvals (tenant_id, status, created_at DESC);

CREATE TABLE ad_sync_jobs (
    id              UUID         PRIMARY KEY,
    tenant_id       UUID         NOT NULL REFERENCES tenants(id),
    connection_id   UUID         NOT NULL,
    idempotency_key VARCHAR(160) NOT NULL,
    status          VARCHAR(24)  NOT NULL,
    accounts_synced INTEGER      NOT NULL DEFAULT 0,
    campaigns_synced INTEGER     NOT NULL DEFAULT 0,
    insights_synced INTEGER      NOT NULL DEFAULT 0,
    error_message   VARCHAR(400),
    started_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    completed_at    TIMESTAMPTZ,
    CONSTRAINT uq_ad_sync_idempotency UNIQUE (tenant_id, idempotency_key),
    CONSTRAINT fk_ad_sync_conn FOREIGN KEY (tenant_id, connection_id) REFERENCES ad_connections(tenant_id, id),
    CONSTRAINT chk_ad_sync_status CHECK (status IN ('RUNNING', 'SUCCEEDED', 'FAILED'))
);

CREATE INDEX idx_ad_sync_tenant_started ON ad_sync_jobs (tenant_id, started_at DESC);

CREATE TABLE lead_attributions (
    id                   UUID         PRIMARY KEY,
    tenant_id            UUID         NOT NULL REFERENCES tenants(id),
    lead_id              UUID         NOT NULL,
    customer_id          UUID         NOT NULL,
    campaign_id          UUID         NOT NULL,
    ad_set_id            UUID,
    provider_ad_id       VARCHAR(120),
    lead_form_id         VARCHAR(120),
    referral_source      VARCHAR(80)  NOT NULL,
    utm_source           VARCHAR(80),
    utm_medium           VARCHAR(80),
    utm_campaign         VARCHAR(120),
    ctwa_clid            VARCHAR(160),
    attribution_confidence VARCHAR(24) NOT NULL,
    idempotency_key      VARCHAR(180) NOT NULL,
    attributed_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_la_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_la_tenant_lead UNIQUE (tenant_id, lead_id),
    CONSTRAINT uq_la_tenant_idempotency UNIQUE (tenant_id, idempotency_key),
    CONSTRAINT fk_la_lead FOREIGN KEY (tenant_id, lead_id) REFERENCES leads(tenant_id, id),
    CONSTRAINT fk_la_customer FOREIGN KEY (tenant_id, customer_id) REFERENCES customers(tenant_id, id),
    CONSTRAINT fk_la_campaign FOREIGN KEY (tenant_id, campaign_id) REFERENCES ad_campaigns(tenant_id, id),
    CONSTRAINT fk_la_adset FOREIGN KEY (tenant_id, ad_set_id) REFERENCES ad_sets(tenant_id, id),
    CONSTRAINT chk_la_confidence CHECK (attribution_confidence IN ('CONFIRMED', 'ESTIMATED'))
);

CREATE INDEX idx_la_tenant_campaign ON lead_attributions (tenant_id, campaign_id, attributed_at DESC);
CREATE INDEX idx_la_tenant_customer ON lead_attributions (tenant_id, customer_id);

CREATE TABLE conversion_events (
    id                   UUID         PRIMARY KEY,
    tenant_id            UUID         NOT NULL REFERENCES tenants(id),
    campaign_id          UUID         NOT NULL,
    lead_attribution_id  UUID,
    customer_id          UUID         NOT NULL,
    booking_id           UUID,
    event_type           VARCHAR(32)  NOT NULL,
    confirmation_status  VARCHAR(24)  NOT NULL,
    revenue_minor        BIGINT       NOT NULL DEFAULT 0,
    currency             CHAR(3)      NOT NULL DEFAULT 'INR',
    idempotency_key      VARCHAR(180) NOT NULL,
    occurred_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_ce_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_ce_tenant_idempotency UNIQUE (tenant_id, idempotency_key),
    CONSTRAINT fk_ce_campaign FOREIGN KEY (tenant_id, campaign_id) REFERENCES ad_campaigns(tenant_id, id),
    CONSTRAINT fk_ce_la FOREIGN KEY (tenant_id, lead_attribution_id) REFERENCES lead_attributions(tenant_id, id),
    CONSTRAINT fk_ce_customer FOREIGN KEY (tenant_id, customer_id) REFERENCES customers(tenant_id, id),
    CONSTRAINT fk_ce_booking FOREIGN KEY (tenant_id, booking_id) REFERENCES bookings(tenant_id, id),
    CONSTRAINT chk_ce_event_type CHECK (event_type IN ('LEAD_CAPTURED', 'BOOKING_CREATED', 'BOOKING_CONFIRMED', 'BOOKING_COMPLETED', 'BOOKING_CANCELLED')),
    CONSTRAINT chk_ce_confirmation CHECK (confirmation_status IN ('CONFIRMED', 'ESTIMATED')),
    CONSTRAINT chk_ce_revenue CHECK (revenue_minor >= 0)
);

CREATE INDEX idx_ce_tenant_campaign ON conversion_events (tenant_id, campaign_id, occurred_at DESC);

-- Organic social publishing foundation (strictly separate from paid advertising spend)
CREATE TABLE social_post_drafts (
    id            UUID          PRIMARY KEY,
    tenant_id     UUID          NOT NULL REFERENCES tenants(id),
    platform      VARCHAR(24)   NOT NULL,
    caption       VARCHAR(2200) NOT NULL,
    media_url     VARCHAR(500),
    status        VARCHAR(24)   NOT NULL DEFAULT 'DRAFT',
    scheduled_at  TIMESTAMPTZ,
    created_by    UUID          NOT NULL REFERENCES users(id),
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_spd_platform CHECK (platform IN ('INSTAGRAM', 'FACEBOOK')),
    CONSTRAINT chk_spd_status CHECK (status IN ('DRAFT', 'PENDING_APPROVAL', 'APPROVED', 'SCHEDULED', 'PUBLISHED', 'CANCELLED'))
);

CREATE INDEX idx_spd_tenant ON social_post_drafts (tenant_id, created_at DESC);
