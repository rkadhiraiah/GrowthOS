-- GrowthOS Sprint 7 Migration (V6): Agentic AI Foundation (GOS-010, GOS-011, GOS-012)
-- Composite (tenant_id, id) foreign keys enforce logical multi-tenancy inside PostgreSQL (NFR-001).
-- Approvals bind immutably to canonical SHA-256 argument hashes to prevent tampering & replay (NFR-005).
-- Existing V1–V5 migrations remain untouched.

CREATE TABLE agent_definitions (
    id                      UUID         PRIMARY KEY,
    tenant_id               UUID         NOT NULL REFERENCES tenants(id),
    agent_key               VARCHAR(64)  NOT NULL,
    display_name            VARCHAR(160) NOT NULL,
    description             VARCHAR(400),
    autonomy_level          VARCHAR(8)   NOT NULL DEFAULT 'L2',
    model_provider          VARCHAR(48)  NOT NULL DEFAULT 'mock',
    model_name              VARCHAR(120) NOT NULL DEFAULT 'mock-deterministic-v1',
    allowed_tools_json      JSONB        NOT NULL DEFAULT '[]'::jsonb,
    max_tool_calls          INTEGER      NOT NULL DEFAULT 8,
    max_model_calls         INTEGER      NOT NULL DEFAULT 4,
    max_tokens_per_run      INTEGER      NOT NULL DEFAULT 4000,
    max_duration_seconds    INTEGER      NOT NULL DEFAULT 30,
    require_approval_writes BOOLEAN      NOT NULL DEFAULT TRUE,
    enabled                 BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_agent_defs_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_agent_defs_tenant_key UNIQUE (tenant_id, agent_key),
    CONSTRAINT chk_agent_defs_autonomy CHECK (autonomy_level IN ('L0', 'L1', 'L2', 'L3', 'L4')),
    CONSTRAINT chk_agent_defs_limits CHECK (
        max_tool_calls > 0 AND max_model_calls > 0 AND max_tokens_per_run > 0 AND max_duration_seconds > 0
    )
);

CREATE INDEX idx_agent_defs_tenant ON agent_definitions (tenant_id, enabled);

CREATE TABLE agent_executions (
    id                    UUID         PRIMARY KEY,
    tenant_id             UUID         NOT NULL REFERENCES tenants(id),
    agent_definition_id   UUID         NOT NULL,
    actor_user_id         UUID         NOT NULL REFERENCES users(id),
    conversation_id       UUID,
    idempotency_key       VARCHAR(160),
    correlation_id        VARCHAR(120),
    status                VARCHAR(32)  NOT NULL,
    user_input_redacted   TEXT         NOT NULL,
    result_summary        TEXT,
    error_code            VARCHAR(64),
    error_message         VARCHAR(400),
    model_provider_used   VARCHAR(48)  NOT NULL,
    model_calls_count     INTEGER      NOT NULL DEFAULT 0,
    tool_calls_count      INTEGER      NOT NULL DEFAULT 0,
    total_tokens          INTEGER      NOT NULL DEFAULT 0,
    duration_ms           BIGINT       NOT NULL DEFAULT 0,
    started_at            TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    completed_at          TIMESTAMPTZ,
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_agent_exec_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT fk_agent_exec_def FOREIGN KEY (tenant_id, agent_definition_id) REFERENCES agent_definitions(tenant_id, id),
    CONSTRAINT chk_agent_exec_status CHECK (
        status IN ('CREATED', 'RUNNING', 'WAITING_FOR_APPROVAL', 'COMPLETED', 'FAILED', 'CANCELLED')
    ),
    CONSTRAINT chk_agent_exec_counts CHECK (
        model_calls_count >= 0 AND tool_calls_count >= 0 AND total_tokens >= 0
    )
);

CREATE UNIQUE INDEX uq_agent_exec_tenant_idempotency
    ON agent_executions (tenant_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX idx_agent_exec_tenant_created ON agent_executions (tenant_id, created_at DESC);
CREATE INDEX idx_agent_exec_tenant_status ON agent_executions (tenant_id, status);

CREATE TABLE agent_tool_calls (
    id                      UUID         PRIMARY KEY,
    tenant_id               UUID         NOT NULL REFERENCES tenants(id),
    execution_id            UUID         NOT NULL,
    tool_name               VARCHAR(80)  NOT NULL,
    permission_level        VARCHAR(32)  NOT NULL,
    arguments_json          JSONB        NOT NULL DEFAULT '{}'::jsonb,
    arguments_sha256        CHAR(64)     NOT NULL,
    policy_decision         VARCHAR(32)  NOT NULL,
    policy_reason           VARCHAR(300),
    execution_status        VARCHAR(32)  NOT NULL,
    result_summary_json     JSONB,
    error_message           VARCHAR(400),
    latency_ms              BIGINT       NOT NULL DEFAULT 0,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_agent_tool_calls_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT fk_agent_tool_calls_exec FOREIGN KEY (tenant_id, execution_id) REFERENCES agent_executions(tenant_id, id),
    CONSTRAINT chk_agent_tool_perm CHECK (
        permission_level IN ('READ', 'PREPARE', 'AUTHORIZED_WRITE', 'SENSITIVE_WRITE')
    ),
    CONSTRAINT chk_agent_tool_policy CHECK (
        policy_decision IN ('ALLOW', 'REQUIRE_APPROVAL', 'DENY')
    ),
    CONSTRAINT chk_agent_tool_exec_status CHECK (
        execution_status IN ('PENDING_APPROVAL', 'SUCCEEDED', 'DENIED', 'FAILED', 'SKIPPED')
    )
);

CREATE INDEX idx_agent_tool_calls_exec ON agent_tool_calls (tenant_id, execution_id, created_at ASC);

CREATE TABLE agent_approvals (
    id                   UUID         PRIMARY KEY,
    tenant_id            UUID         NOT NULL REFERENCES tenants(id),
    execution_id         UUID         NOT NULL,
    tool_call_id         UUID,
    agent_key            VARCHAR(64)  NOT NULL,
    tool_name            VARCHAR(80)  NOT NULL,
    permission_level     VARCHAR(32)  NOT NULL,
    parameters_json      JSONB        NOT NULL,
    parameters_sha256    CHAR(64)     NOT NULL,
    required_role        VARCHAR(48)  NOT NULL DEFAULT 'MANAGER',
    status               VARCHAR(24)  NOT NULL DEFAULT 'PENDING',
    requested_by_user_id UUID         NOT NULL REFERENCES users(id),
    decided_by_user_id   UUID REFERENCES users(id),
    decision_note        VARCHAR(300),
    executed_once        BOOLEAN      NOT NULL DEFAULT FALSE,
    expires_at           TIMESTAMPTZ  NOT NULL,
    decided_at           TIMESTAMPTZ,
    executed_at          TIMESTAMPTZ,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_agent_approvals_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT fk_agent_approvals_exec FOREIGN KEY (tenant_id, execution_id) REFERENCES agent_executions(tenant_id, id),
    CONSTRAINT fk_agent_approvals_tool_call FOREIGN KEY (tenant_id, tool_call_id) REFERENCES agent_tool_calls(tenant_id, id),
    CONSTRAINT chk_agent_approvals_status CHECK (
        status IN ('PENDING', 'APPROVED', 'REJECTED', 'EXPIRED')
    )
);

CREATE INDEX idx_agent_approvals_tenant_status ON agent_approvals (tenant_id, status, expires_at ASC);

CREATE TABLE agent_memory (
    id           UUID         PRIMARY KEY,
    tenant_id    UUID         NOT NULL REFERENCES tenants(id),
    agent_key    VARCHAR(64)  NOT NULL,
    scope_key    VARCHAR(160) NOT NULL,
    memory_key   VARCHAR(120) NOT NULL,
    content_json JSONB        NOT NULL DEFAULT '{}'::jsonb,
    expires_at   TIMESTAMPTZ,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_agent_memory_scope UNIQUE (tenant_id, agent_key, scope_key, memory_key)
);

CREATE INDEX idx_agent_memory_lookup ON agent_memory (tenant_id, agent_key, scope_key);

CREATE TABLE agent_usage (
    id                    UUID        PRIMARY KEY,
    tenant_id             UUID        NOT NULL REFERENCES tenants(id),
    execution_id          UUID        NOT NULL,
    model_provider        VARCHAR(48) NOT NULL,
    model_name            VARCHAR(120) NOT NULL,
    input_tokens          INTEGER     NOT NULL DEFAULT 0,
    output_tokens         INTEGER     NOT NULL DEFAULT 0,
    estimated_cost_micros BIGINT      NOT NULL DEFAULT 0,
    currency              CHAR(3)     NOT NULL DEFAULT 'INR',
    is_estimated          BOOLEAN     NOT NULL DEFAULT TRUE,
    recorded_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_agent_usage_exec FOREIGN KEY (tenant_id, execution_id) REFERENCES agent_executions(tenant_id, id),
    CONSTRAINT chk_agent_usage_non_neg CHECK (
        input_tokens >= 0 AND output_tokens >= 0 AND estimated_cost_micros >= 0
    )
);

CREATE INDEX idx_agent_usage_tenant_recorded ON agent_usage (tenant_id, recorded_at DESC);

CREATE TABLE agent_evaluations (
    id              UUID         PRIMARY KEY,
    tenant_id       UUID         NOT NULL REFERENCES tenants(id),
    agent_key       VARCHAR(64)  NOT NULL,
    case_key        VARCHAR(80)  NOT NULL,
    scenario_name   VARCHAR(160) NOT NULL,
    input_prompt    TEXT         NOT NULL,
    expected_status VARCHAR(64)  NOT NULL,
    actual_status   VARCHAR(64)  NOT NULL,
    passed          BOOLEAN      NOT NULL,
    details_json    JSONB        NOT NULL DEFAULT '{}'::jsonb,
    evaluated_by    UUID         NOT NULL REFERENCES users(id),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_agent_evals_tenant_created ON agent_evaluations (tenant_id, created_at DESC);
