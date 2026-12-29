# GrowthOS — Initial Database Design

**Document Status:** Baseline v1.0  
**Date:** 2026-12-27  
**Engine:** PostgreSQL 18.x/19.x + `pgvector` · Migrations: Flyway (`backend/src/main/resources/db/migration/`)  

---

## 1. Design Standards

1. **Primary Keys:** UUIDv7 (time-ordered, generated in app or PG helper) for non-enumerable IDs and index locality.
2. **Logical Multi-Tenancy:** Every business-owned table **must** include `tenant_id UUID NOT NULL` referencing `tenants(id)`. Documented exceptions: global reference tables (`plans`, `provider_rate_cards`, `permission_catalog`, `tenants` itself).
3. **Composite Tenant Foreign Keys:** Where feasible, enforce `(tenant_id, id)` unique constraints and composite foreign keys so a row in Tenant A can never reference a parent row in Tenant B even under application bugs.
4. **Row-Level Security (RLS) Readiness:** Phase 1 enforces `tenant_id` in repository/service layers + composite FKs + automated isolation tests. Sprint 11 hardening adds PostgreSQL RLS policies using `app.current_tenant_id` session setting as defense-in-depth.
5. **Timestamps & Soft Delete:** `created_at TIMESTAMPTZ NOT NULL`, `updated_at TIMESTAMPTZ NOT NULL`; store all timestamps in UTC, convert at API/UI edge using tenant/branch IANA timezone (`Asia/Kolkata` default).
6. **Monetary Values:** Store exact amounts as `BIGINT` minor units (e.g., paise for `INR`) or `NUMERIC(14,4)` for unit message/token rates alongside ISO `currency CHAR(3)`. Never use floating-point types for money.
7. **Secrets:** External API tokens stored solely as AES-256-GCM ciphertext (`bytea`/`text` with key version metadata).

---

## 2. Core Entity-Relationship Diagram

```mermaid
erDiagram
    TENANTS ||--o{ BRANCHES : has
    TENANTS ||--o{ MEMBERSHIPS : has
    USERS ||--o{ MEMBERSHIPS : holds
    TENANTS ||--o{ CUSTOMERS : owns
    TENANTS ||--o{ LEADS : tracks
    CUSTOMERS ||--o{ LEADS : converts
    CUSTOMERS ||--o{ CONSENT_RECORDS : gives
    TENANTS ||--o{ SERVICE_CATEGORIES : defines
    SERVICE_CATEGORIES ||--o{ SERVICES : groups
    BRANCHES ||--o{ AVAILABILITY_RULES : schedules
    CUSTOMERS ||--o{ BOOKINGS : makes
    SERVICES ||--o{ BOOKINGS : booked_for
    BRANCHES ||--o{ BOOKINGS : hosted_at
    TENANTS ||--o{ CHANNEL_ACCOUNTS : connects
    CUSTOMERS ||--o{ CONVERSATIONS : participates
    CONVERSATIONS ||--o{ MESSAGES : contains
    TENANTS ||--o{ CAMPAIGNS : runs
    CAMPAIGNS ||--o{ BROADCAST_RECIPIENTS : targets
    TENANTS ||--o{ OUTBOX_EVENTS : emits
    TENANTS ||--o{ AI_AGENTS : configures
    AI_AGENTS ||--o{ AGENT_RUNS : executes
    AGENT_RUNS ||--o{ APPROVAL_REQUESTS : pauses_for
    TENANTS ||--o{ KNOWLEDGE_EMBEDDINGS : isolates
```

---

## 3. Baseline Table Inventory (Planned Flyway Migrations)

### V1 — Identity, Tenants & Audit (`identity`, `shared`)
- `tenants`: `id`, `slug` (UNIQUE), `name`, `status`, `default_timezone`, `default_currency`, `branding_json`, `plan_code`, `created_at`, `updated_at`
- `branches`: `id`, `tenant_id`, `name`, `code`, `address_json`, `timezone`, `phone`, `is_active`, UNIQUE `(tenant_id, code)`
- `users`: `id`, `email` (UNIQUE lowercase), `full_name`, `external_subject` (OIDC sub, nullable), `password_hash` (dev/local only), `status`
- `memberships`: `id`, `tenant_id`, `user_id`, `role_code`, `branch_scope_json` (`ALL` or array of branch IDs), `status`, UNIQUE `(tenant_id, user_id)`
- `audit_logs`: `id`, `tenant_id` (nullable only for platform-level events), `actor_type` (`USER`/`AI_AGENT`/`SYSTEM`), `actor_id`, `action`, `resource_type`, `resource_id`, `metadata_json` (masked PII), `ip_hash`, `created_at` *(append-only)*

### V3 — CRM & Lead Management (`crm` — Implemented in Sprint 4)
*(Composite `(tenant_id, id)` foreign keys enforce cross-tenant integrity directly inside PostgreSQL.)*
- `customers`: `id`, `tenant_id`, `first_name`, `last_name`, `email`, `phone`, `company_name`, `source`, `status` (`ACTIVE`/`ARCHIVED`), `created_at`, `updated_at`, `archived_at`
  - `UNIQUE (tenant_id, id)` · partial unique indexes on `(tenant_id, LOWER(email))` and `(tenant_id, phone)` where active
  - `CHECK` sync between `status` and `archived_at`
- `leads`: `id`, `tenant_id`, `customer_id` (nullable, composite FK -> `customers(tenant_id, id)`), `title`, `description`, `status` (`NEW`/`CONTACTED`/`QUALIFIED`/`PROPOSAL`/`WON`/`LOST`), `source`, `estimated_value NUMERIC(14,2)`, `currency CHAR(3)`, `assigned_to` (FK -> `users(id)`), `created_at`, `updated_at`, `closed_at`
  - `UNIQUE (tenant_id, id)` · `CHECK` non-negative value · `CHECK` sync between `WON`/`LOST` and `closed_at`
- `customer_notes`: `id`, `tenant_id`, `customer_id` (composite FK -> `customers(tenant_id, id)`), `author_user_id`, `body`, `created_at`, `updated_at`, `archived_at`
- `lead_activities`: `id`, `tenant_id`, `lead_id` (composite FK -> `leads(tenant_id, id)`), `activity_type` (`LEAD_CREATED`/`LEAD_UPDATED`/`STATUS_CHANGED`/`ASSIGNEE_CHANGED`/`LEAD_CLOSED`), `actor_user_id`, `summary`, `previous_value`, `new_value`, `metadata_json`, `created_at`
- `lead_assignment_history`: `id`, `tenant_id`, `lead_id` (composite FK -> `leads(tenant_id, id)`), `previous_assignee_id`, `new_assignee_id`, `assigned_by_user_id`, `created_at`

### V4 — WhatsApp Messaging, Consent & Usage (`messaging` — Implemented in Sprint 5)
*(8 tables; UUID PKs, composite `(tenant_id, id)` unique & FK constraints, partial unique indexes for idempotency, retention timestamps.)*
- `channel_connections`: `id`, `tenant_id`, `channel_key` (UNIQUE), `provider` (`MOCK_WHATSAPP`/`META_CLOUD`), `display_name`, `waba_id`, `phone_number_id`, `display_phone`, `api_version`, `encrypted_access_token`, `encrypted_app_secret`, `verify_token_hash`, `auto_create_lead`, `status` (`ACTIVE`/`PAUSED`/`DISCONNECTED`), `created_at`, `updated_at`
  - `UNIQUE (tenant_id, id)` · `UNIQUE (provider, phone_number_id)`
- `conversations`: `id`, `tenant_id`, `channel_connection_id` (composite FK -> `channel_connections`), `customer_id` (composite FK -> `customers`), `lead_id` (nullable, composite FK -> `leads`), `status` (`OPEN`/`PENDING`/`RESOLVED`/`HANDED_OFF`), `last_customer_message_at`, `last_message_at`, `last_message_preview`, `unread_count`, `created_at`, `updated_at`
  - `UNIQUE (tenant_id, id)` · `UNIQUE (tenant_id, channel_connection_id, customer_id)`
- `messages`: `id`, `tenant_id`, `conversation_id` (composite FK -> `conversations`), `direction` (`INBOUND`/`OUTBOUND`), `provider_message_id`, `message_type` (`TEXT`/`TEMPLATE`/`INTERACTIVE`/`MEDIA`), `category` (`SERVICE`/`UTILITY`/`MARKETING`/`AUTHENTICATION`), `template_name`, `body_text`, `status` (`QUEUED`/`SENT`/`DELIVERED`/`READ`/`FAILED`), `error_code`, `error_message`, `idempotency_key`, `sent_by_user_id`, `created_at`, `updated_at`
  - `UNIQUE (tenant_id, id)` · partial unique indexes on `(tenant_id, provider_message_id)` and `(tenant_id, idempotency_key)` where not null
- `message_delivery_events`: `id`, `tenant_id`, `message_id` (composite FK -> `messages`), `status`, `event_timestamp`, `error_code`, `error_message`, `created_at` *(append-only)*
- `webhook_events`: `id`, `tenant_id`, `channel_connection_id` (composite FK -> `channel_connections`), `idempotency_key`, `event_type` (`MESSAGE`/`STATUS`/`OTHER`), `signature_valid`, `processing_status`, `payload_sha256 CHAR(64)`, `error_summary`, `received_at`, `retention_until`
  - `UNIQUE (channel_connection_id, idempotency_key)`
- `customer_consents`: `id`, `tenant_id`, `customer_id` (composite FK -> `customers`), `channel` (`WHATSAPP`/`SMS`/`EMAIL`), `category` (`MARKETING`/`UTILITY`), `status` (`OPTED_IN`/`OPTED_OUT`/`WITHDRAWN`), `suppressed`, `source`, `evidence_note`, `recorded_by_user_id`, `recorded_at` *(append-only)*
- `message_templates`: `id`, `tenant_id`, `channel_connection_id` (composite FK -> `channel_connections`), `template_name`, `language`, `category` (`MARKETING`/`UTILITY`/`AUTHENTICATION`), `body_template`, `approval_status` (`DRAFT`/`PENDING`/`APPROVED`/`REJECTED`), `estimated_unit_cost_minor`, `currency CHAR(3)`, `created_at`, `updated_at`
  - `UNIQUE (tenant_id, channel_connection_id, template_name, language)`
- `messaging_usage`: `id`, `tenant_id`, `message_id` (composite FK -> `messages`), `channel_connection_id` (composite FK -> `channel_connections`), `category`, `direction`, `estimated_cost_minor`, `currency CHAR(3)`, `is_estimated`, `recorded_at`
  - `UNIQUE (tenant_id, message_id)`

### V5 — Service Catalogue, Resource Availability & Bookings (`booking` — Implemented in Sprint 6)
*(11 tables + `btree_gist` extension; UUID PKs, composite `(tenant_id, id)` & `(tenant_id, branch_id, id)` FKs, GiST exclusion constraint preventing concurrent double-booking.)*
- `service_categories`: `id`, `tenant_id`, `name`, `description`, `sort_order`, `active`, `created_at`, `updated_at`, `archived_at` · `UNIQUE (tenant_id, id)` · partial unique active name
- `services`: `id`, `tenant_id`, `category_id` (composite FK -> `service_categories`), `name`, `description`, `duration_minutes` (`CHECK 1..1440`), `buffer_minutes` (`CHECK 0..240`), `price_minor_units` (`CHECK >= 0`), `currency CHAR(3)`, `active`, `created_at`, `updated_at`, `archived_at`
- `service_branch_availability`: `(tenant_id, service_id, branch_id)` PK, `available`, `override_price_minor_units` (`CHECK >= 0`)
- `branch_operating_hours`: `id`, `tenant_id`, `branch_id`, `day_of_week` (`1..7`), `open_time`, `close_time`, `is_closed` · `UNIQUE (tenant_id, branch_id, day_of_week)`
- `staff_resources`: `id`, `tenant_id`, `branch_id` (composite FK -> `branches`), `user_id` (nullable FK -> `users`), `name`, `role_title`, `active`, `created_at`, `updated_at`, `archived_at` · `UNIQUE (tenant_id, branch_id, id)`
- `resource_services`: `(tenant_id, resource_id, service_id)` PK *(service eligibility mapping)*
- `resource_availability`: `id`, `tenant_id`, `resource_id`, `day_of_week` (`1..7`), `start_time`, `end_time`, `slot_interval_minutes` (`5..240`), `active`
- `resource_time_off`: `id`, `tenant_id`, `resource_id`, `start_at`, `end_at` (`CHECK end_at > start_at`), `reason`, `created_by_user_id`
- `bookings`: `id`, `tenant_id`, `branch_id`, `customer_id`, `service_id`, `resource_id` (composite FK `(tenant_id, branch_id, resource_id)` -> `staff_resources`), `booking_ref`, `start_at`, `end_at`, `status` (`PENDING`/`CONFIRMED`/`COMPLETED`/`CANCELLED`/`NO_SHOW`), `price_minor_units`, `currency CHAR(3)`, `notes`, `idempotency_key`, `created_by_user_id`
  - Partial `UNIQUE (tenant_id, idempotency_key)` where not null
  - **`EXCLUDE USING gist (tenant_id WITH =, resource_id WITH =, tstzrange(start_at, end_at, '[)') WITH &&) WHERE (status IN ('PENDING', 'CONFIRMED'))`** (`ex_bookings_no_overlap`)
- `booking_status_history`: append-only status transitions (`previous_status`, `new_status`, `actor_user_id`, `reason`, `created_at`)
- `booking_reschedule_history`: append-only reschedule log (`previous/new resource_id`, `start_at`, `end_at`, `actor_user_id`, `reason`, `created_at`)

### V6 — Agentic AI Foundation (`agent` — Implemented in Sprint 7)
*(7 tables; UUID PKs, composite `(tenant_id, id)` FKs, immutable SHA-256 approval bindings, execution idempotency, tenant-scoped memory.)*
- `agent_definitions`: `id`, `tenant_id`, `agent_key`, `display_name`, `description`, `autonomy_level` (`L0`..`L4`), `model_provider`, `model_name`, `allowed_tools_json`, `max_tool_calls`, `max_model_calls`, `max_tokens_per_run`, `max_duration_seconds`, `require_approval_writes`, `enabled` · `UNIQUE (tenant_id, agent_key)`
- `agent_executions`: `id`, `tenant_id`, `agent_definition_id`, `actor_user_id`, `conversation_id`, `idempotency_key` (partial unique), `correlation_id`, `status` (`CREATED`/`RUNNING`/`WAITING_FOR_APPROVAL`/`COMPLETED`/`FAILED`/`CANCELLED`), `user_input_redacted`, `result_summary`, `error_code`, `error_message`, `model_provider_used`, `model_calls_count`, `tool_calls_count`, `total_tokens`, `duration_ms`, `started_at`, `completed_at`
- `agent_tool_calls`: `id`, `tenant_id`, `execution_id`, `tool_name`, `permission_level` (`READ`/`PREPARE`/`AUTHORIZED_WRITE`/`SENSITIVE_WRITE`), `arguments_json` (redacted), `arguments_sha256 CHAR(64)`, `policy_decision` (`ALLOW`/`REQUIRE_APPROVAL`/`DENY`), `policy_reason`, `execution_status`, `result_summary_json`, `error_message`, `latency_ms`
- `agent_approvals`: `id`, `tenant_id`, `execution_id`, `tool_call_id`, `agent_key`, `tool_name`, `permission_level`, `parameters_json`, `parameters_sha256 CHAR(64)`, `required_role`, `status` (`PENDING`/`APPROVED`/`REJECTED`/`EXPIRED`), `requested_by_user_id`, `decided_by_user_id`, `decision_note`, `executed_once`, `expires_at`, `decided_at`, `executed_at`
- `agent_memory`: `id`, `tenant_id`, `agent_key`, `scope_key`, `memory_key`, `content_json`, `expires_at` · `UNIQUE (tenant_id, agent_key, scope_key, memory_key)`
- `agent_usage`: `id`, `tenant_id`, `execution_id`, `model_provider`, `model_name`, `input_tokens`, `output_tokens`, `estimated_cost_micros`, `currency CHAR(3)`, `is_estimated`, `recorded_at`
- `agent_evaluations`: `id`, `tenant_id`, `agent_key`, `case_key`, `scenario_name`, `input_prompt`, `expected_status`, `actual_status`, `passed`, `details_json`, `evaluated_by`, `created_at`

### Upcoming Migrations (Planned Sprints 8+)
*(Note: Broadcasts, Meta advertising, analytics rollups, and automation outbox follow in Sprints 8–10.)*

### V3 — Service Catalogue & Bookings (`catalogue`, `booking`)
- `service_categories`: `id`, `tenant_id`, `name`, `sort_order`, `is_active`
- `services`: `id`, `tenant_id`, `category_id`, `name`, `description`, `duration_minutes`, `buffer_minutes`, `price_minor`, `currency`, `capacity_per_slot`, `is_active`
- `branch_services`: `tenant_id`, `branch_id`, `service_id`, `override_price_minor`, `is_enabled`, PK `(tenant_id, branch_id, service_id)`
- `availability_rules`: `id`, `tenant_id`, `branch_id`, `day_of_week` (1–7), `open_time`, `close_time`, `slot_interval_minutes`, `is_closed`
- `availability_exceptions`: `id`, `tenant_id`, `branch_id`, `exception_date`, `is_closed`, `open_time`, `close_time`, `reason`
- `bookings`: `id`, `tenant_id`, `branch_id`, `customer_id`, `lead_id`, `service_id`, `booking_ref`, `slot_start_utc`, `slot_end_utc`, `status` (`PENDING`/`CONFIRMED`/`RESCHEDULED`/`CANCELLED`/`COMPLETED`/`NO_SHOW`), `snapshot_price_minor`, `snapshot_currency`, `snapshot_duration_minutes`, `idempotency_key`, `source_channel`, `notes`, `version` (optimistic lock)
  - UNIQUE `(tenant_id, idempotency_key)` where not null
  - **Concurrency Guard:** `slot_allocations` table or PostgreSQL transaction-level advisory lock / exclusion constraint on `(tenant_id, branch_id, service_id, slot_start_utc)` tracking active capacity so 10 concurrent bookings for capacity=1 permit **exactly 1** confirmation.

### V4 — WhatsApp Messaging, Inbox & Broadcasts (`messaging`)
- `channel_accounts`: `id`, `tenant_id`, `provider` (`WHATSAPP_CLOUD`/`MOCK_WHATSAPP`), `waba_id`, `phone_number_id`, `display_phone`, `encrypted_access_token`, `encrypted_app_secret`, `webhook_verify_token_hash`, `key_version`, `status`, UNIQUE `(provider, phone_number_id)`
- `message_templates`: `id`, `tenant_id`, `channel_account_id`, `provider_template_name`, `category` (`MARKETING`/`UTILITY`/`AUTHENTICATION`), `language`, `body_schema_json`, `approval_status` (`DRAFT`/`PENDING`/`APPROVED`/`REJECTED`)
- `conversations`: `id`, `tenant_id`, `branch_id`, `customer_id`, `channel_account_id`, `status` (`OPEN`/`PENDING`/`RESOLVED`/`HANDED_OFF`), `assigned_user_id`, `last_customer_message_at` (used to enforce 24h service window!), `active_flow_state_json`, `version`
- `messages`: `id`, `tenant_id`, `conversation_id`, `direction` (`INBOUND`/`OUTBOUND`), `provider_message_id`, `message_type` (`TEXT`/`TEMPLATE`/`INTERACTIVE`/`MEDIA`), `content_json`, `status` (`QUEUED`/`SENT`/`DELIVERED`/`READ`/`FAILED`), `error_code`, `created_at`
  - UNIQUE `(tenant_id, provider_message_id)` where not null *(webhook idempotency)*
- `broadcasts`: `id`, `tenant_id`, `template_id`, `name`, `segment_filter_json`, `estimated_recipient_count`, `estimated_cost_minor`, `currency`, `status` (`DRAFT`/`PENDING_APPROVAL`/`APPROVED`/`SCHEDULED`/`DISPATCHING`/`COMPLETED`/`CANCELLED`), `approved_by`, `approved_at`, `scheduled_at`
- `broadcast_recipients`: `id`, `tenant_id`, `broadcast_id`, `customer_id`, `message_id`, `status` (`PENDING`/`SKIPPED_NO_CONSENT`/`SENT`/`DELIVERED`/`READ`/`FAILED`), UNIQUE `(tenant_id, broadcast_id, customer_id)`

### V5 — Advertising, Social Lite, Analytics & Billing (`advertising`, `analytics`, `billing`)
- `ad_accounts`: `id`, `tenant_id`, `provider` (`META_ADS`/`MOCK_META_ADS`), `external_account_id`, `encrypted_token`, `key_version`, `status`
- `campaigns`: `id`, `tenant_id`, `ad_account_id`, `external_campaign_id`, `name`, `objective`, `status` (`DRAFT_LOCAL`/`PENDING_APPROVAL`/`APPROVED`/`ACTIVE`/`PAUSED`/`COMPLETED`), `daily_budget_minor`, `currency`, `approved_by`, `approved_at`
- `campaign_daily_metrics`: `id`, `tenant_id`, `campaign_id`, `metric_date`, `impressions`, `clicks`, `spend_minor`, `leads_count`, `bookings_count`, `revenue_minor`, UNIQUE `(tenant_id, campaign_id, metric_date)`
- `social_posts`: `id`, `tenant_id`, `channel` (`INSTAGRAM`/`FACEBOOK`), `caption`, `media_object_keys_json`, `scheduled_at`, `status` (`DRAFT`/`SCHEDULED`/`PUBLISHED`/`FAILED`)
- `dashboard_layouts`: `id`, `tenant_id`, `user_id` (nullable for role default), `role_code`, `preset_name`, `layout_json`, `updated_at`
- `usage_ledger`: `id`, `tenant_id`, `event_id` (UNIQUE per tenant), `meter_type` (`WA_MARKETING`/`WA_UTILITY`/`WA_SERVICE`/`AI_INPUT_TOKENS`/`AI_OUTPUT_TOKENS`/`STORAGE_BYTES`), `quantity`, `unit_cost_micros`, `currency`, `is_estimated`, `recorded_at`
- `provider_rate_cards`: *(global reference)* `id`, `provider`, `region`, `category`, `unit_cost_micros`, `currency`, `effective_from`, `effective_to`

### V6 — Automation Engine (`automation`)
- `outbox_events`: `id`, `tenant_id`, `event_type`, `aggregate_type`, `aggregate_id`, `payload_json`, `correlation_id`, `status` (`PENDING`/`PUBLISHED`/`FAILED`), `retry_count`, `next_attempt_at`, `created_at`
- `processed_events`: `consumer_name`, `event_id`, `processed_at`, PK `(consumer_name, event_id)` *(consumer idempotency)*
- `automation_rules`: `id`, `tenant_id`, `name`, `trigger_event`, `condition_json`, `action_json`, `is_active`, `version`
- `workflow_executions`: `id`, `tenant_id`, `rule_id`, `event_id`, `status` (`RUNNING`/`SUCCEEDED`/`RETRYING`/`DLQ`), `attempts`, `last_error`, `started_at`, `finished_at`

### V7 — Agentic AI Engine (`ai`)
- `ai_agents`: `id`, `tenant_id`, `agent_key`, `display_name`, `autonomy_level` (`L0`..`L4`), `system_prompt`, `prompt_version`, `allowed_tools_json`, `model_provider`, `model_name`, `max_tokens_per_run`, `max_tool_calls`, `is_enabled`
- `agent_runs`: `id`, `tenant_id`, `agent_id`, `conversation_id`, `correlation_id`, `status` (`RUNNING`/`AWAITING_APPROVAL`/`COMPLETED`/`BLOCKED`/`FAILED`/`HANDED_OFF`), `input_tokens`, `output_tokens`, `estimated_cost_micros`, `latency_ms`, `error_code`, `created_at`
- `agent_tool_calls`: `id`, `tenant_id`, `run_id`, `tool_name`, `risk_tier`, `arguments_json` (sanitized), `policy_decision` (`ALLOW`/`REQUIRE_APPROVAL`/`DENY`), `result_status`, `latency_ms`
- `approval_requests`: `id`, `tenant_id`, `run_id`, `source_type` (`AI_TOOL`/`BROADCAST`/`AD_CAMPAIGN`), `resource_summary`, `payload_json`, `required_role`, `status` (`PENDING`/`APPROVED`/`REJECTED`/`EXPIRED`), `decided_by`, `decided_at`, `expires_at`, `decision_note`
- `knowledge_documents`: `id`, `tenant_id`, `title`, `source_type`, `storage_key`, `status`, `created_at`
- `knowledge_embeddings`: `id`, `tenant_id`, `document_id`, `chunk_index`, `content_text`, `embedding vector(1536)` *(or configured dim)*, `metadata_json` — HNSW/IVFFlat index with mandatory `tenant_id` filtering on every query.

## Sprint 8 Tables (`V7__sprint8_broadcasts_automation.sql`)

All 10 tables use UUID primary keys, composite `(tenant_id, id)` foreign keys, and strict PostgreSQL `CHECK` constraints:

- `audience_segments`: Saved structured CRM filter rules (`filters_json` JSONB).
- `broadcast_campaigns`: Campaign drafts/lifecycle, limits (`max_recipients`, `rate_limit_per_minute`, `spending_limit_minor`), `approval_snapshot_sha256`.
- `broadcast_recipients`: Per-recipient snapshot, `idempotency_key` unique per tenant, delivery/skip status (`SKIPPED_CONSENT_WITHDRAWN`, `DEAD_LETTER`, `PENDING_RECONCILIATION`, etc.).
- `broadcast_approvals`: Immutable SHA-256 snapshot approvals with expiry and invalidation tracking.
- `dispatch_jobs`: Durable queue indexed by `idx_dj_claimable (status, next_run_at ASC)` for concurrent `FOR UPDATE SKIP LOCKED` claiming.
- `dispatch_attempts`: Per-attempt latency, retryable flag, provider message ID, and error summary.
- `dead_letter_jobs`: Exhausted or non-retryable failures awaiting manager resolution.
- `workflow_definitions`: Tenant-scoped deterministic workflows with strict trigger & action allowlists.
- `workflow_executions`: Execution audit rows (`RUNNING`, `SUCCEEDED`, `AWAITING_APPROVAL`, `FAILED`, `SKIPPED`).
- `workflow_steps`: Per-step deterministic execution log (`CREATE_TASK`, `RECORD_ACTIVITY`, `PREPARE_MESSAGE`, `REQUEST_APPROVAL`, `SCHEDULE_NOTIFICATION`).

## Sprint 9 Tables (`V8__sprint9_meta_ads_attribution.sql`)

All tables use UUID primary keys, composite `(tenant_id, id)` foreign keys, and strict PostgreSQL `CHECK` constraints:

- `ad_connections`: Tenant-scoped Meta Ads connections (`MOCK_META_ADS` / `META_CLOUD_ADS`), AES-256-GCM encrypted credentials.
- `ad_accounts`: Synced ad accounts with currency, timezone, and `daily_spend_cap_minor`.
- `ad_campaigns`: Draft/approval/active/paused lifecycle, budget, audience/placements JSONB, creative metadata, `approval_snapshot_sha256`.
- `ad_sets`, `ad_creatives`: Ad-set audience/budget/schedule and creative metadata.
- `ad_insights`: Timestamped daily performance snapshots (`PROVIDER_REPORTED` vs `SIMULATED_MOCK`).
- `ad_approvals`: Immutable SHA-256 approval records binding account, objective, budget, audience, placements, creative, and schedule.
- `ad_sync_jobs`: Idempotent synchronization execution records.
- `lead_attributions`: Deterministic lead-to-campaign links (`CONFIRMED` vs `ESTIMATED`, unique per `(tenant_id, lead_id)`).
- `conversion_events`: Idempotent booking and revenue conversion events (`LEAD_CAPTURED`, `BOOKING_CREATED`, `BOOKING_CONFIRMED`, `BOOKING_COMPLETED`, `BOOKING_CANCELLED`).
- `social_post_drafts`: Organic Instagram/Facebook post drafts kept strictly separate from paid advertising spend.

## Sprint 10 Tables (`V9__sprint10_analytics_dashboards.sql`)

All tables use UUID primary keys, composite `(tenant_id, id)` foreign keys, JSONB configuration, and optimistic locking (`version`):

- `dashboard_templates`: 4 predefined system templates (`SERVICE_BUSINESS`, `RETAIL_BUSINESS`, `MARKETING_AGENCY`, `EXECUTIVE_OVERVIEW`).
- `dashboards`: Tenant-scoped saved dashboards with `visibility`, `allowed_roles_json`, partial unique default per owner, and `@Version`.
- `dashboard_widgets`: Approved widget instances (`widget_type` CHECK, `col_span` 1–12, `row_span` 1–4, `position_order`, `visible`, `config_json`, `allowed_roles_json`).
- `dashboard_preferences`: Per-user default dashboard, date range, and timezone override.
- `analytics_snapshots`: Optional lightweight snapshot cache table.
- `report_exports`: CSV export metadata, audit record, and formula-safe generated CSV payload (zero raw PII).
