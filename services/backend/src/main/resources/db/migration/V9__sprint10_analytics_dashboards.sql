-- GrowthOS Sprint 10 Migration (V9): Unified Analytics & Customizable Dashboards
-- Composite (tenant_id, id) foreign keys enforce logical multi-tenancy inside PostgreSQL (NFR-001).
-- Optimistic locking (version) protects concurrent dashboard edits.
-- Existing V1–V8 migrations remain untouched.

CREATE TABLE dashboard_templates (
    id            UUID         PRIMARY KEY,
    template_key  VARCHAR(64)  NOT NULL UNIQUE,
    name          VARCHAR(120) NOT NULL,
    description   VARCHAR(400) NOT NULL,
    business_type VARCHAR(64)  NOT NULL,
    layout_json   JSONB        NOT NULL DEFAULT '[]'::jsonb,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

INSERT INTO dashboard_templates (id, template_key, name, description, business_type, layout_json) VALUES
(
    '10000000-0000-0000-0000-000000000001',
    'SERVICE_BUSINESS',
    'Service Business',
    'Daily appointments, booking conversion, WhatsApp enquiries, and confirmed revenue.',
    'SERVICE',
    '[{"widgetType":"KPI_CARD","title":"Bookings & Conversion","metricKey":"bookings.summary","colSpan":6,"rowSpan":1},{"widgetType":"KPI_CARD","title":"Revenue Summary","metricKey":"bookings.revenue","colSpan":6,"rowSpan":1},{"widgetType":"STATUS_SUMMARY","title":"CRM Lead Pipeline","metricKey":"crm.leads_by_status","colSpan":6,"rowSpan":1},{"widgetType":"KPI_CARD","title":"WhatsApp Engagement","metricKey":"messaging.summary","colSpan":6,"rowSpan":1},{"widgetType":"ACTIVITY_FEED","title":"AI Agent Activity","metricKey":"agents.summary","colSpan":12,"rowSpan":1}]'::jsonb
),
(
    '10000000-0000-0000-0000-000000000002',
    'RETAIL_BUSINESS',
    'Retail Business',
    'Customer growth, WhatsApp conversations, broadcast reach, and campaign results.',
    'RETAIL',
    '[{"widgetType":"KPI_CARD","title":"Customer Growth","metricKey":"crm.customers","colSpan":4,"rowSpan":1},{"widgetType":"FUNNEL","title":"Lead Funnel","metricKey":"crm.leads_by_status","colSpan":4,"rowSpan":1},{"widgetType":"KPI_CARD","title":"Broadcast Performance","metricKey":"broadcasts.summary","colSpan":4,"rowSpan":1},{"widgetType":"BAR_CHART","title":"WhatsApp Summary","metricKey":"messaging.summary","colSpan":6,"rowSpan":1},{"widgetType":"DATA_TABLE","title":"Meta Ads Outcomes","metricKey":"ads.summary","colSpan":6,"rowSpan":1}]'::jsonb
),
(
    '10000000-0000-0000-0000-000000000003',
    'MARKETING_AGENCY',
    'Marketing Agency',
    'Ad spend, CTR, CPC, attributed leads, confirmed bookings, and ROAS.',
    'AGENCY',
    '[{"widgetType":"KPI_CARD","title":"Ad Spend & ROAS","metricKey":"ads.roas","colSpan":6,"rowSpan":1},{"widgetType":"KPI_CARD","title":"Attributed Conversions","metricKey":"ads.conversions","colSpan":6,"rowSpan":1},{"widgetType":"DATA_TABLE","title":"Broadcast Campaigns","metricKey":"broadcasts.summary","colSpan":6,"rowSpan":1},{"widgetType":"FUNNEL","title":"Lead Conversion","metricKey":"crm.leads_by_status","colSpan":6,"rowSpan":1}]'::jsonb
),
(
    '10000000-0000-0000-0000-000000000004',
    'EXECUTIVE_OVERVIEW',
    'Executive Overview',
    'Cross-module KPIs spanning CRM, WhatsApp, bookings, broadcasts, ads, and AI agents.',
    'EXECUTIVE',
    '[{"widgetType":"KPI_CARD","title":"CRM Overview","metricKey":"crm.customers","colSpan":4,"rowSpan":1},{"widgetType":"KPI_CARD","title":"Booking Revenue","metricKey":"bookings.revenue","colSpan":4,"rowSpan":1},{"widgetType":"KPI_CARD","title":"Meta Ads ROAS","metricKey":"ads.roas","colSpan":4,"rowSpan":1},{"widgetType":"STATUS_SUMMARY","title":"Messaging Health","metricKey":"messaging.summary","colSpan":6,"rowSpan":1},{"widgetType":"STATUS_SUMMARY","title":"Broadcast Reach","metricKey":"broadcasts.summary","colSpan":6,"rowSpan":1},{"widgetType":"PIE_CHART","title":"AI Executions & Approvals","metricKey":"agents.summary","colSpan":12,"rowSpan":1}]'::jsonb
)
ON CONFLICT (template_key) DO NOTHING;

CREATE TABLE dashboards (
    id                 UUID         PRIMARY KEY,
    tenant_id          UUID         NOT NULL REFERENCES tenants(id),
    owner_user_id      UUID         NOT NULL REFERENCES users(id),
    template_key       VARCHAR(64),
    name               VARCHAR(160) NOT NULL,
    description        VARCHAR(400),
    visibility         VARCHAR(24)  NOT NULL DEFAULT 'TENANT_SHARED',
    allowed_roles_json JSONB        NOT NULL DEFAULT '["OWNER","ADMIN","MANAGER","SALES_AGENT","SUPPORT_AGENT","BRANCH_MANAGER"]'::jsonb,
    is_default         BOOLEAN      NOT NULL DEFAULT FALSE,
    version            BIGINT       NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    archived_at        TIMESTAMPTZ,
    CONSTRAINT uq_dashboards_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT chk_dashboards_visibility CHECK (visibility IN ('PRIVATE', 'ROLE_BASED', 'TENANT_SHARED'))
);

CREATE UNIQUE INDEX uq_dashboards_default_per_owner
    ON dashboards (tenant_id, owner_user_id)
    WHERE is_default = TRUE AND archived_at IS NULL;

CREATE INDEX idx_dashboards_tenant ON dashboards (tenant_id, created_at DESC);

CREATE TABLE dashboard_widgets (
    id                 UUID         PRIMARY KEY,
    tenant_id          UUID         NOT NULL REFERENCES tenants(id),
    dashboard_id       UUID         NOT NULL,
    widget_type        VARCHAR(32)  NOT NULL,
    title              VARCHAR(120) NOT NULL,
    metric_key         VARCHAR(80)  NOT NULL,
    position_order     INTEGER      NOT NULL DEFAULT 0,
    col_span           INTEGER      NOT NULL DEFAULT 6,
    row_span           INTEGER      NOT NULL DEFAULT 1,
    visible            BOOLEAN      NOT NULL DEFAULT TRUE,
    config_json        JSONB        NOT NULL DEFAULT '{}'::jsonb,
    allowed_roles_json JSONB        NOT NULL DEFAULT '[]'::jsonb,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_dashboard_widgets_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT fk_dw_dashboard FOREIGN KEY (tenant_id, dashboard_id) REFERENCES dashboards(tenant_id, id) ON DELETE CASCADE,
    CONSTRAINT chk_dw_type CHECK (widget_type IN (
        'KPI_CARD', 'LINE_CHART', 'BAR_CHART', 'PIE_CHART',
        'FUNNEL', 'DATA_TABLE', 'STATUS_SUMMARY', 'ACTIVITY_FEED'
    )),
    CONSTRAINT chk_dw_spans CHECK (col_span >= 1 AND col_span <= 12 AND row_span >= 1 AND row_span <= 4)
);

CREATE INDEX idx_dw_dashboard_order ON dashboard_widgets (tenant_id, dashboard_id, position_order ASC);

CREATE TABLE dashboard_preferences (
    id                   UUID        PRIMARY KEY,
    tenant_id            UUID        NOT NULL REFERENCES tenants(id),
    user_id              UUID        NOT NULL REFERENCES users(id),
    default_dashboard_id UUID,
    default_range_days   INTEGER     NOT NULL DEFAULT 30,
    timezone_override    VARCHAR(64),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_dp_tenant_user UNIQUE (tenant_id, user_id),
    CONSTRAINT fk_dp_dashboard FOREIGN KEY (tenant_id, default_dashboard_id) REFERENCES dashboards(tenant_id, id),
    CONSTRAINT chk_dp_range CHECK (default_range_days >= 1 AND default_range_days <= 366)
);

CREATE TABLE analytics_snapshots (
    id           UUID        PRIMARY KEY,
    tenant_id    UUID        NOT NULL REFERENCES tenants(id),
    domain       VARCHAR(32) NOT NULL,
    period_key   VARCHAR(80) NOT NULL,
    payload_json JSONB       NOT NULL,
    computed_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at   TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_as_tenant_domain_period UNIQUE (tenant_id, domain, period_key)
);

CREATE INDEX idx_as_tenant_expires ON analytics_snapshots (tenant_id, expires_at);

CREATE TABLE report_exports (
    id                UUID         PRIMARY KEY,
    tenant_id         UUID         NOT NULL REFERENCES tenants(id),
    requested_by      UUID         NOT NULL REFERENCES users(id),
    domain            VARCHAR(32)  NOT NULL,
    format            VARCHAR(16)  NOT NULL DEFAULT 'CSV',
    period_from       TIMESTAMPTZ  NOT NULL,
    period_to         TIMESTAMPTZ  NOT NULL,
    business_timezone VARCHAR(64)  NOT NULL,
    status            VARCHAR(24)  NOT NULL,
    row_count         INTEGER      NOT NULL DEFAULT 0,
    content_csv       TEXT,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_re_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT chk_re_domain CHECK (domain IN ('OVERVIEW', 'CRM', 'MESSAGING', 'BOOKINGS', 'BROADCASTS', 'ADS', 'AGENTS')),
    CONSTRAINT chk_re_format CHECK (format IN ('CSV')),
    CONSTRAINT chk_re_status CHECK (status IN ('COMPLETED', 'FAILED'))
);

CREATE INDEX idx_re_tenant_created ON report_exports (tenant_id, created_at DESC);
