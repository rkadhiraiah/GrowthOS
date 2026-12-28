-- GrowthOS Sprint 5 Migration (V4): WhatsApp Business Messaging & Consent Engine
-- Composite (tenant_id, id) foreign keys enforce tenant integrity inside PostgreSQL.
-- Existing V1, V2, and V3 migrations remain untouched.

CREATE TABLE channel_connections (
    id                     UUID         PRIMARY KEY,
    tenant_id              UUID         NOT NULL REFERENCES tenants(id),
    channel_key            VARCHAR(80)  NOT NULL UNIQUE,
    provider               VARCHAR(32)  NOT NULL,
    display_name           VARCHAR(160) NOT NULL,
    waba_id                VARCHAR(80),
    phone_number_id        VARCHAR(80)  NOT NULL,
    display_phone          VARCHAR(32),
    api_version            VARCHAR(16)  NOT NULL DEFAULT 'v22.0',
    encrypted_access_token TEXT,
    encrypted_app_secret   TEXT,
    verify_token_hash      VARCHAR(128) NOT NULL,
    key_version            INTEGER      NOT NULL DEFAULT 1,
    auto_create_lead       BOOLEAN      NOT NULL DEFAULT TRUE,
    status                 VARCHAR(24)  NOT NULL DEFAULT 'ACTIVE',
    created_at             TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at             TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_channel_connections_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_channel_connections_provider_phone UNIQUE (provider, phone_number_id),
    CONSTRAINT chk_channel_provider CHECK (provider IN ('MOCK_WHATSAPP', 'META_CLOUD')),
    CONSTRAINT chk_channel_status CHECK (status IN ('ACTIVE', 'PAUSED', 'DISCONNECTED'))
);

CREATE INDEX idx_channel_connections_tenant ON channel_connections (tenant_id);

CREATE TABLE conversations (
    id                       UUID        PRIMARY KEY,
    tenant_id                UUID        NOT NULL REFERENCES tenants(id),
    channel_connection_id    UUID        NOT NULL,
    customer_id              UUID        NOT NULL,
    lead_id                  UUID,
    status                   VARCHAR(24) NOT NULL DEFAULT 'OPEN',
    assigned_user_id         UUID REFERENCES users(id),
    last_customer_message_at TIMESTAMPTZ,
    last_message_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_message_preview     VARCHAR(200),
    unread_count             INTEGER     NOT NULL DEFAULT 0,
    created_at               TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at               TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_conversations_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_conversations_channel_customer UNIQUE (tenant_id, channel_connection_id, customer_id),
    CONSTRAINT fk_conversations_channel FOREIGN KEY (tenant_id, channel_connection_id) REFERENCES channel_connections(tenant_id, id),
    CONSTRAINT fk_conversations_customer FOREIGN KEY (tenant_id, customer_id) REFERENCES customers(tenant_id, id),
    CONSTRAINT fk_conversations_lead FOREIGN KEY (tenant_id, lead_id) REFERENCES leads(tenant_id, id),
    CONSTRAINT chk_conversations_status CHECK (status IN ('OPEN', 'PENDING', 'RESOLVED', 'HANDED_OFF'))
);

CREATE INDEX idx_conversations_tenant_last_msg ON conversations (tenant_id, last_message_at DESC);
CREATE INDEX idx_conversations_tenant_status ON conversations (tenant_id, status);

CREATE TABLE messages (
    id                  UUID         PRIMARY KEY,
    tenant_id           UUID         NOT NULL REFERENCES tenants(id),
    conversation_id     UUID         NOT NULL,
    direction           VARCHAR(16)  NOT NULL,
    provider_message_id VARCHAR(160),
    message_type        VARCHAR(24)  NOT NULL,
    category            VARCHAR(24)  NOT NULL,
    template_name       VARCHAR(160),
    body_text           TEXT,
    status              VARCHAR(24)  NOT NULL,
    error_code          VARCHAR(64),
    error_message       VARCHAR(300),
    idempotency_key     VARCHAR(160),
    sent_by_user_id     UUID REFERENCES users(id),
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_messages_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT fk_messages_conversation FOREIGN KEY (tenant_id, conversation_id) REFERENCES conversations(tenant_id, id),
    CONSTRAINT chk_messages_direction CHECK (direction IN ('INBOUND', 'OUTBOUND')),
    CONSTRAINT chk_messages_type CHECK (message_type IN ('TEXT', 'TEMPLATE', 'INTERACTIVE', 'MEDIA')),
    CONSTRAINT chk_messages_category CHECK (category IN ('SERVICE', 'UTILITY', 'MARKETING', 'AUTHENTICATION')),
    CONSTRAINT chk_messages_status CHECK (status IN ('QUEUED', 'SENT', 'DELIVERED', 'READ', 'FAILED'))
);

CREATE UNIQUE INDEX uq_messages_tenant_provider_msg
    ON messages (tenant_id, provider_message_id)
    WHERE provider_message_id IS NOT NULL;

CREATE UNIQUE INDEX uq_messages_tenant_idempotency
    ON messages (tenant_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX idx_messages_conversation_created ON messages (tenant_id, conversation_id, created_at ASC);

CREATE TABLE message_delivery_events (
    id                 UUID         PRIMARY KEY,
    tenant_id          UUID         NOT NULL REFERENCES tenants(id),
    message_id         UUID         NOT NULL,
    status             VARCHAR(24)  NOT NULL,
    provider_timestamp TIMESTAMPTZ,
    error_code         VARCHAR(64),
    error_detail       VARCHAR(300),
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_delivery_events_message FOREIGN KEY (tenant_id, message_id) REFERENCES messages(tenant_id, id),
    CONSTRAINT chk_delivery_status CHECK (status IN ('QUEUED', 'SENT', 'DELIVERED', 'READ', 'FAILED'))
);

CREATE INDEX idx_delivery_events_msg_created ON message_delivery_events (tenant_id, message_id, created_at DESC);

CREATE TABLE webhook_events (
    id                    UUID         PRIMARY KEY,
    tenant_id             UUID         NOT NULL REFERENCES tenants(id),
    channel_connection_id UUID         NOT NULL,
    idempotency_key       VARCHAR(200) NOT NULL,
    event_type            VARCHAR(48)  NOT NULL,
    signature_valid       BOOLEAN      NOT NULL,
    processing_status     VARCHAR(24)  NOT NULL,
    payload_sha256        CHAR(64)     NOT NULL,
    error_summary         VARCHAR(300),
    received_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    processed_at          TIMESTAMPTZ,
    retention_until       TIMESTAMPTZ  NOT NULL,
    CONSTRAINT fk_webhook_events_channel FOREIGN KEY (tenant_id, channel_connection_id) REFERENCES channel_connections(tenant_id, id),
    CONSTRAINT uq_webhook_channel_idempotency UNIQUE (channel_connection_id, idempotency_key),
    CONSTRAINT chk_webhook_processing_status CHECK (processing_status IN ('PROCESSED', 'DUPLICATE', 'FAILED'))
);

CREATE INDEX idx_webhook_events_tenant_received ON webhook_events (tenant_id, received_at DESC);

CREATE TABLE customer_consents (
    id                  UUID         PRIMARY KEY,
    tenant_id           UUID         NOT NULL REFERENCES tenants(id),
    customer_id         UUID         NOT NULL,
    channel             VARCHAR(24)  NOT NULL DEFAULT 'WHATSAPP',
    category            VARCHAR(24)  NOT NULL,
    status              VARCHAR(24)  NOT NULL,
    suppressed          BOOLEAN      NOT NULL DEFAULT FALSE,
    source              VARCHAR(80)  NOT NULL,
    evidence_note       VARCHAR(300),
    recorded_by_user_id UUID REFERENCES users(id),
    recorded_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    retention_until     TIMESTAMPTZ,
    CONSTRAINT fk_customer_consents_customer FOREIGN KEY (tenant_id, customer_id) REFERENCES customers(tenant_id, id),
    CONSTRAINT chk_consent_channel CHECK (channel IN ('WHATSAPP', 'SMS', 'EMAIL')),
    CONSTRAINT chk_consent_category CHECK (category IN ('MARKETING', 'UTILITY')),
    CONSTRAINT chk_consent_status CHECK (status IN ('OPTED_IN', 'OPTED_OUT', 'WITHDRAWN'))
);

CREATE INDEX idx_customer_consents_lookup
    ON customer_consents (tenant_id, customer_id, channel, category, recorded_at DESC);

CREATE TABLE message_templates (
    id                       UUID         PRIMARY KEY,
    tenant_id                UUID         NOT NULL REFERENCES tenants(id),
    channel_connection_id    UUID         NOT NULL,
    template_name            VARCHAR(160) NOT NULL,
    language                 VARCHAR(16)  NOT NULL DEFAULT 'en',
    category                 VARCHAR(24)  NOT NULL,
    body_template            TEXT         NOT NULL,
    approval_status          VARCHAR(24)  NOT NULL DEFAULT 'DRAFT',
    estimated_unit_cost_minor BIGINT      NOT NULL DEFAULT 0,
    currency                 CHAR(3)      NOT NULL DEFAULT 'INR',
    created_at               TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at               TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_templates_channel FOREIGN KEY (tenant_id, channel_connection_id) REFERENCES channel_connections(tenant_id, id),
    CONSTRAINT uq_templates_channel_name_lang UNIQUE (tenant_id, channel_connection_id, template_name, language),
    CONSTRAINT chk_template_category CHECK (category IN ('MARKETING', 'UTILITY', 'AUTHENTICATION')),
    CONSTRAINT chk_template_approval CHECK (approval_status IN ('DRAFT', 'PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT chk_template_cost_non_neg CHECK (estimated_unit_cost_minor >= 0)
);

CREATE TABLE messaging_usage (
    id                    UUID        PRIMARY KEY,
    tenant_id             UUID        NOT NULL REFERENCES tenants(id),
    message_id            UUID        NOT NULL,
    channel_connection_id UUID        NOT NULL,
    category              VARCHAR(24) NOT NULL,
    direction             VARCHAR(16) NOT NULL,
    unit_cost_minor       BIGINT      NOT NULL DEFAULT 0,
    currency              CHAR(3)     NOT NULL DEFAULT 'INR',
    is_estimated          BOOLEAN     NOT NULL DEFAULT TRUE,
    recorded_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_messaging_usage_tenant_msg UNIQUE (tenant_id, message_id),
    CONSTRAINT fk_usage_message FOREIGN KEY (tenant_id, message_id) REFERENCES messages(tenant_id, id),
    CONSTRAINT fk_usage_channel FOREIGN KEY (tenant_id, channel_connection_id) REFERENCES channel_connections(tenant_id, id),
    CONSTRAINT chk_usage_cost_non_neg CHECK (unit_cost_minor >= 0)
);

CREATE INDEX idx_messaging_usage_tenant_recorded ON messaging_usage (tenant_id, recorded_at DESC);
