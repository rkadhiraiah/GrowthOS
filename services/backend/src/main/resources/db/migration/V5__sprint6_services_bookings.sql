-- GrowthOS Sprint 6 Migration (V5): Service Catalogue, Resource Availability & Booking Engine
-- Composite (tenant_id, id) foreign keys enforce tenant integrity inside PostgreSQL (NFR-001).
-- PostgreSQL GiST exclusion constraint prevents overlapping active bookings under concurrency (NFR-003).
-- Existing V1, V2, V3, and V4 migrations remain untouched.

CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE service_categories (
    id          UUID         PRIMARY KEY,
    tenant_id   UUID         NOT NULL REFERENCES tenants(id),
    name        VARCHAR(120) NOT NULL,
    description VARCHAR(300),
    sort_order  INTEGER      NOT NULL DEFAULT 0,
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    archived_at TIMESTAMPTZ,
    CONSTRAINT uq_service_categories_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT chk_service_categories_archive_sync CHECK ((active = TRUE AND archived_at IS NULL) OR (active = FALSE))
);

CREATE UNIQUE INDEX uq_service_categories_active_name
    ON service_categories (tenant_id, LOWER(name))
    WHERE archived_at IS NULL;

CREATE TABLE services (
    id               UUID         PRIMARY KEY,
    tenant_id        UUID         NOT NULL REFERENCES tenants(id),
    category_id      UUID,
    name             VARCHAR(160) NOT NULL,
    description      VARCHAR(500),
    duration_minutes INTEGER      NOT NULL,
    buffer_minutes   INTEGER      NOT NULL DEFAULT 0,
    price_minor_units BIGINT      NOT NULL DEFAULT 0,
    currency         CHAR(3)      NOT NULL DEFAULT 'INR',
    active           BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    archived_at      TIMESTAMPTZ,
    CONSTRAINT uq_services_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT fk_services_category FOREIGN KEY (tenant_id, category_id) REFERENCES service_categories(tenant_id, id),
    CONSTRAINT chk_services_duration_pos CHECK (duration_minutes > 0 AND duration_minutes <= 1440),
    CONSTRAINT chk_services_buffer_non_neg CHECK (buffer_minutes >= 0 AND buffer_minutes <= 240),
    CONSTRAINT chk_services_price_non_neg CHECK (price_minor_units >= 0),
    CONSTRAINT chk_services_archive_sync CHECK ((active = TRUE AND archived_at IS NULL) OR (active = FALSE))
);

CREATE INDEX idx_services_tenant_active ON services (tenant_id, active);
CREATE INDEX idx_services_tenant_category ON services (tenant_id, category_id);

CREATE TABLE service_branch_availability (
    tenant_id                 UUID        NOT NULL REFERENCES tenants(id),
    service_id                UUID        NOT NULL,
    branch_id                 UUID        NOT NULL,
    available                 BOOLEAN     NOT NULL DEFAULT TRUE,
    override_price_minor_units BIGINT,
    created_at                TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at                TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (tenant_id, service_id, branch_id),
    CONSTRAINT fk_sba_service FOREIGN KEY (tenant_id, service_id) REFERENCES services(tenant_id, id),
    CONSTRAINT fk_sba_branch FOREIGN KEY (tenant_id, branch_id) REFERENCES branches(tenant_id, id),
    CONSTRAINT chk_sba_override_price_non_neg CHECK (override_price_minor_units IS NULL OR override_price_minor_units >= 0)
);

CREATE TABLE branch_operating_hours (
    id          UUID        PRIMARY KEY,
    tenant_id   UUID        NOT NULL REFERENCES tenants(id),
    branch_id   UUID        NOT NULL,
    day_of_week SMALLINT    NOT NULL,
    open_time   TIME        NOT NULL,
    close_time  TIME        NOT NULL,
    is_closed   BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_branch_hours_day UNIQUE (tenant_id, branch_id, day_of_week),
    CONSTRAINT fk_branch_hours_branch FOREIGN KEY (tenant_id, branch_id) REFERENCES branches(tenant_id, id),
    CONSTRAINT chk_branch_hours_dow CHECK (day_of_week BETWEEN 1 AND 7),
    CONSTRAINT chk_branch_hours_window CHECK (is_closed = TRUE OR close_time > open_time)
);

CREATE TABLE staff_resources (
    id          UUID         PRIMARY KEY,
    tenant_id   UUID         NOT NULL REFERENCES tenants(id),
    branch_id   UUID         NOT NULL,
    user_id     UUID REFERENCES users(id),
    name        VARCHAR(160) NOT NULL,
    role_title  VARCHAR(120),
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    archived_at TIMESTAMPTZ,
    CONSTRAINT uq_staff_resources_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_staff_resources_tenant_branch_id UNIQUE (tenant_id, branch_id, id),
    CONSTRAINT fk_staff_resources_branch FOREIGN KEY (tenant_id, branch_id) REFERENCES branches(tenant_id, id),
    CONSTRAINT chk_staff_resources_archive_sync CHECK ((active = TRUE AND archived_at IS NULL) OR (active = FALSE))
);

CREATE INDEX idx_staff_resources_tenant_branch ON staff_resources (tenant_id, branch_id, active);

CREATE TABLE resource_services (
    tenant_id   UUID        NOT NULL REFERENCES tenants(id),
    resource_id UUID        NOT NULL,
    service_id  UUID        NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (tenant_id, resource_id, service_id),
    CONSTRAINT fk_rs_resource FOREIGN KEY (tenant_id, resource_id) REFERENCES staff_resources(tenant_id, id),
    CONSTRAINT fk_rs_service FOREIGN KEY (tenant_id, service_id) REFERENCES services(tenant_id, id)
);

CREATE TABLE resource_availability (
    id                    UUID        PRIMARY KEY,
    tenant_id             UUID        NOT NULL REFERENCES tenants(id),
    resource_id           UUID        NOT NULL,
    day_of_week           SMALLINT    NOT NULL,
    start_time            TIME        NOT NULL,
    end_time              TIME        NOT NULL,
    slot_interval_minutes INTEGER     NOT NULL DEFAULT 30,
    active                BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_ra_resource FOREIGN KEY (tenant_id, resource_id) REFERENCES staff_resources(tenant_id, id),
    CONSTRAINT chk_ra_dow CHECK (day_of_week BETWEEN 1 AND 7),
    CONSTRAINT chk_ra_time CHECK (end_time > start_time),
    CONSTRAINT chk_ra_interval_pos CHECK (slot_interval_minutes >= 5 AND slot_interval_minutes <= 240)
);

CREATE INDEX idx_ra_resource_dow ON resource_availability (tenant_id, resource_id, day_of_week);

CREATE TABLE resource_time_off (
    id                 UUID         PRIMARY KEY,
    tenant_id          UUID         NOT NULL REFERENCES tenants(id),
    resource_id        UUID         NOT NULL,
    start_at           TIMESTAMPTZ  NOT NULL,
    end_at             TIMESTAMPTZ  NOT NULL,
    reason             VARCHAR(240),
    created_by_user_id UUID REFERENCES users(id),
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_rto_resource FOREIGN KEY (tenant_id, resource_id) REFERENCES staff_resources(tenant_id, id),
    CONSTRAINT chk_rto_range CHECK (end_at > start_at)
);

CREATE INDEX idx_rto_resource_range ON resource_time_off (tenant_id, resource_id, start_at, end_at);

CREATE TABLE bookings (
    id                 UUID         PRIMARY KEY,
    tenant_id          UUID         NOT NULL REFERENCES tenants(id),
    branch_id          UUID         NOT NULL,
    customer_id        UUID         NOT NULL,
    service_id         UUID         NOT NULL,
    resource_id        UUID         NOT NULL,
    booking_ref        VARCHAR(32)  NOT NULL,
    start_at           TIMESTAMPTZ  NOT NULL,
    end_at             TIMESTAMPTZ  NOT NULL,
    status             VARCHAR(24)  NOT NULL DEFAULT 'PENDING',
    price_minor_units  BIGINT       NOT NULL DEFAULT 0,
    currency           CHAR(3)      NOT NULL DEFAULT 'INR',
    notes              VARCHAR(500),
    idempotency_key    VARCHAR(160),
    created_by_user_id UUID         NOT NULL REFERENCES users(id),
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_bookings_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_bookings_tenant_ref UNIQUE (tenant_id, booking_ref),
    CONSTRAINT fk_bookings_branch FOREIGN KEY (tenant_id, branch_id) REFERENCES branches(tenant_id, id),
    CONSTRAINT fk_bookings_customer FOREIGN KEY (tenant_id, customer_id) REFERENCES customers(tenant_id, id),
    CONSTRAINT fk_bookings_service FOREIGN KEY (tenant_id, service_id) REFERENCES services(tenant_id, id),
    CONSTRAINT fk_bookings_resource_branch FOREIGN KEY (tenant_id, branch_id, resource_id) REFERENCES staff_resources(tenant_id, branch_id, id),
    CONSTRAINT chk_bookings_range CHECK (end_at > start_at),
    CONSTRAINT chk_bookings_price_non_neg CHECK (price_minor_units >= 0),
    CONSTRAINT chk_bookings_status CHECK (status IN ('PENDING', 'CONFIRMED', 'COMPLETED', 'CANCELLED', 'NO_SHOW')),
    -- Concurrency-safe database-level exclusion preventing overlapping active bookings for the same resource.
    CONSTRAINT ex_bookings_no_overlap EXCLUDE USING gist (
        tenant_id WITH =,
        resource_id WITH =,
        tstzrange(start_at, end_at, '[)') WITH &&
    ) WHERE (status IN ('PENDING', 'CONFIRMED'))
);

CREATE UNIQUE INDEX uq_bookings_tenant_idempotency
    ON bookings (tenant_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX idx_bookings_tenant_start ON bookings (tenant_id, start_at DESC);
CREATE INDEX idx_bookings_tenant_status ON bookings (tenant_id, status);
CREATE INDEX idx_bookings_tenant_branch_start ON bookings (tenant_id, branch_id, start_at);

CREATE TABLE booking_status_history (
    id              UUID         PRIMARY KEY,
    tenant_id       UUID         NOT NULL REFERENCES tenants(id),
    booking_id      UUID         NOT NULL,
    previous_status VARCHAR(24),
    new_status      VARCHAR(24)  NOT NULL,
    actor_user_id   UUID         NOT NULL REFERENCES users(id),
    reason          VARCHAR(300),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_bsh_booking FOREIGN KEY (tenant_id, booking_id) REFERENCES bookings(tenant_id, id),
    CONSTRAINT chk_bsh_new_status CHECK (new_status IN ('PENDING', 'CONFIRMED', 'COMPLETED', 'CANCELLED', 'NO_SHOW'))
);

CREATE INDEX idx_bsh_booking_created ON booking_status_history (tenant_id, booking_id, created_at DESC);

CREATE TABLE booking_reschedule_history (
    id                   UUID         PRIMARY KEY,
    tenant_id            UUID         NOT NULL REFERENCES tenants(id),
    booking_id           UUID         NOT NULL,
    previous_resource_id UUID         NOT NULL,
    new_resource_id      UUID         NOT NULL,
    previous_start_at    TIMESTAMPTZ  NOT NULL,
    previous_end_at      TIMESTAMPTZ  NOT NULL,
    new_start_at         TIMESTAMPTZ  NOT NULL,
    new_end_at           TIMESTAMPTZ  NOT NULL,
    actor_user_id        UUID         NOT NULL REFERENCES users(id),
    reason               VARCHAR(300),
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_brh_booking FOREIGN KEY (tenant_id, booking_id) REFERENCES bookings(tenant_id, id),
    CONSTRAINT fk_brh_prev_resource FOREIGN KEY (tenant_id, previous_resource_id) REFERENCES staff_resources(tenant_id, id),
    CONSTRAINT fk_brh_new_resource FOREIGN KEY (tenant_id, new_resource_id) REFERENCES staff_resources(tenant_id, id)
);

CREATE INDEX idx_brh_booking_created ON booking_reschedule_history (tenant_id, booking_id, created_at DESC);
