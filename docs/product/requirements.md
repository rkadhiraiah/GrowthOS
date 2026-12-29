# GrowthOS — Requirements Catalog

**Document Status:** Approved Baseline v1.1  
**Date:** 2026-12-27  
**Priority Scale:** `P0` (MVP Critical) · `P1` (MVP Core) · `P2` (Phase 2) · `P3` (Phase 3 / Enterprise)

---

## 1. Canonical Feature Requirements (`GOS-001` to `GOS-020`)

| ID | Feature | Phase | Priority | Key Linked Functional IDs |
| :--- | :--- | :---: | :---: | :--- |
| `GOS-001` | Multi-tenant business onboarding | MVP | `P0` | `FR-001`, `FR-002` |
| `GOS-002` | Authentication and authorization | MVP | `P0` | `FR-011`, `SEC-001`, `SEC-002` |
| `GOS-003` | Customer CRM | MVP (Implemented S4) | `P0` | `FR-007`, `CMP-001` (consent implemented S5) |
| `GOS-004` | WhatsApp Business integration | MVP (Implemented S5) | `P0` | `FR-003`, `SEC-003`, `SEC-004` |
| `GOS-005` | Shared messaging inbox | MVP (Implemented S5) | `P0` | `FR-004`, `CMP-004` |
| `GOS-006` | Service catalogue | MVP (Implemented S6) | `P0` | `FR-005` |
| `GOS-007` | Appointment booking | MVP (Implemented S6) | `P0` | `FR-006` |
| `GOS-008` | Lead management | MVP (Implemented S4) | `P0` | `FR-007` |
| `GOS-009` | Basic analytics dashboard | MVP (Unified S10) | `P1` | `FR-009`, `UX-001` |
| `GOS-010` | Agent registry and tool interfaces | MVP (Implemented S7) | `P1` | `AI-001`, `AI-002`, `AI-003` |
| `GOS-011` | AI-assisted booking | MVP (Implemented S7) | `P1` | `AI-003`, `AI-006`, `AI-007` |
| `GOS-012` | Human approval system | MVP (Implemented S7) | `P0` | `AI-004`, `AI-005` |
| `GOS-013` | Consent-based bulk messaging | Phase 2 (Implemented S8) | `P2` | `FR-008`, `FR-012`, `FR-014` |
| `GOS-014` | Facebook/Instagram advertising | Phase 2 (Implemented S9) | `P2` | `FR-008`, `RPT-002` |
| `GOS-015` | Social media publishing | Phase 2 (Foundation S9) | `P2` | `FR-013` |
| `GOS-016` | Advanced marketing analytics | Phase 2 (Implemented S10) | `P2` | `RPT-001`, `RPT-002`, `RPT-003` |
| `GOS-017` | Customizable dashboard | Phase 2 (Implemented S10) | `P2` | `FR-010`, `UX-002`, `UX-003` |
| `GOS-018` | Multi-agent orchestration | Phase 2 | `P2` | `AI-003` (L3/L4) |
| `GOS-019` | Agency management | Phase 3 | `P3` | `ENT-001` |
| `GOS-020` | Enterprise customization | Phase 3 | `P3` | `ENT-002`, `ENT-003` |

---

## 2. Canonical Non-Functional Requirements (`NFR-001` to `NFR-010`)

| ID | Requirement | Priority | Acceptance Criteria | Verification / Test Scenario |
| :--- | :--- | :---: | :--- | :--- |
| `NFR-001` | **No unauthorized cross-tenant access.** | `P0` | Every business table has `tenant_id NOT NULL`; server-side `TenantContext` derived solely from verified auth/webhook mapping; composite FKs; PG RLS in S11. | Tenant A token requesting/mutating Tenant B UUID returns `404`/`403`; vector search returns 0 Tenant B docs. |
| `NFR-002` | **External webhook processing must be idempotent.** | `P0` | Unique `(tenant_id, provider_message_id)` and event deduplication store prevent duplicate processing. | Replaying identical webhook payload 3× creates 1 message and triggers 1 downstream action. |
| `NFR-003` | **Concurrent bookings must not double-book a slot.** | `P0` | Atomic PostgreSQL slot lock / capacity constraint + booking `idempotency_key`. | 10 parallel POST requests for last slot (`capacity=1`) -> exactly 1 returns `201`, 9 return `409 Conflict`. |
| `NFR-004` | **External integrations must have retry and failure-handling policies.** | `P0` | Transient `429`/`5xx` retried w/ capped exponential backoff + jitter; non-retryable `4xx` fail fast; exhausted jobs enter inspectable DLQ/failed table (in-DB scheduler default, RabbitMQ optional). | Simulated WhatsApp `503` retries 3 times then marks failed/DLQ; replay succeeds once without duplicate send. |
| `NFR-005` | **Sensitive agent actions must require authorization.** | `P0` | `PolicyEngine` + `ApprovalService` block mutations above autonomy level or marked `SENSITIVE_MUTATION` until human approval. | L2 booking/discount/broadcast action stays `PENDING` approval; zero DB mutation until owner approves. |
| `NFR-006` | **AI models must be replaceable.** | `P0` | `ModelProvider` interface via Spring AI decouples agents from any single LLM vendor (`MockModelProvider`, optional `Ollama`, cloud BYOK). | Switching provider config executes identical booking tool test suite with zero domain code changes. |
| `NFR-007` | **Core business functions must work without AI.** | `P0` | Auth, CRM, inbox, catalogue, deterministic WhatsApp booking, consent enforcement, and analytics require zero LLM availability. | Disable `ai.enabled=false` / stop LLM -> full booking E2E passes. |
| `NFR-008` | **All significant business and agent actions must be auditable.** | `P0` | Append-only `audit_logs` and `agent_tool_calls` capture actor, tenant, action, resource, masked metadata, policy decision, timestamp. | Role change, booking cancel, approval decision, and denied AI call each produce immutable audit rows. |
| `NFR-009` | **Local development must work with mock external integrations.** | `P0` | `@Profile({"local", "test"})` binds `MockWhatsAppAdapter`, `MockMetaAdsAdapter`, `MockSocialAdapter`, `MockModelProvider`. | Full build, test suite, and local E2E demo run offline with zero API keys or spend. |
| `NFR-010` | **CI/CD must validate security, tests, and builds.** | `P0` | CI gates secret scan, lint/type-check, unit + Modulith tests, integration/isolation tests, dependency/container scan, and build. *(Sprint 11 implemented least-privilege CI, `npm ci`, advisory `npm audit`, staging Compose check, artifact uploads, rate limiting, security headers, JSON logs; remote Actions run pending push authorization.)* | Intentional failing test or hardcoded secret fails pipeline before merge/build. |

---

## 3. Detailed Functional Requirements (`FR`)

### FR-001: Business Registration (`GOS-001`)
- **Business Value:** Self-serve tenant signup without manual engineering setup.
- **Priority:** `P0` · **Dependencies:** `SEC-001`
- **Acceptance Criteria:** Creates pending user + unique business slug; rejects duplicate email (`409`); ignores/rejects client-supplied `tenant_id`.
- **Test Scenarios:** Valid signup (`201`); duplicate email (`409`); spoofed `tenant_id` ignored.

### FR-002: Tenant Onboarding & Branch Setup (`GOS-001`)
- **Business Value:** Fast, isolated workspace setup for Indian appointment businesses.
- **Priority:** `P0` · **Dependencies:** `FR-001`, `NFR-001`
- **Acceptance Criteria:** Atomically provisions `tenant`, default `branch` (`Asia/Kolkata`, `INR`), business hours, `BUSINESS_OWNER` membership, and onboarding checklist.
- **Test Scenarios:** Atomic rollback on error; new tenant cannot see seeded demo tenant.

### FR-003: WhatsApp Business Account Connection (`GOS-004`)
- **Business Value:** Policy-compliant official messaging with zero local credential cost.
- **Priority:** `P0` · **Dependencies:** `FR-002`, `SEC-003`, `NFR-009`
- **Acceptance Criteria:** Encrypted tokens at rest (masked in GET); `GET` webhook challenge verification; `MockWhatsAppAdapter` selectable locally.
- **Test Scenarios:** Valid challenge returns `hub.challenge`; bad verify token (`403`); secret masked in responses.

### FR-004: Customer Conversation Management / Shared Inbox (`GOS-005`)
- **Business Value:** Replaces personal phones with a team inbox linked to CRM & bookings.
- **Priority:** `P0` · **Dependencies:** `FR-003`, `FR-007`, `NFR-002`
- **Acceptance Criteria:** Idempotent inbound webhook ingestion; 24h window enforcement; agent assignment, status (`OPEN`/`PENDING`/`RESOLVED`/`HANDED_OFF`), internal notes, delivery status tracking.
- **Test Scenarios:** Replay webhook ×3 -> 1 message; invalid HMAC (`401`); out-of-window free-form send (`422`).

### FR-005: Service Catalogue & Availability Rules (`GOS-006`)
- **Business Value:** Single source of truth for prices, durations, capacity, and hours.
- **Priority:** `P0` · **Dependencies:** `FR-002`
- **Acceptance Criteria:** Tenant-scoped CRUD for categories, services (minor currency units, duration, buffer, capacity), branch overrides, and holidays; deactivated services cannot be booked.
- **Test Scenarios:** Deactivated service booking returns `409`; price change preserves historical booking snapshots.

### FR-006: Appointment Availability, Booking & Lifecycle (`GOS-007`)
- **Business Value:** Core zero-app revenue flow eliminating double bookings and missed after-hours enquiries.
- **Priority:** `P0` · **Dependencies:** `FR-004`, `FR-005`, `NFR-003`, `NFR-007`
- **Acceptance Criteria:** Deterministic slot calculation; atomic concurrency lock; create/confirm/reschedule/cancel/complete/no-show; idempotency keys; confirmation/reminder events.
- **Test Scenarios:** 10 concurrent POSTs for 1 slot -> 1×`201`, 9×`409`; reschedule swaps slot atomically; works with AI disabled.

### FR-007: Customer CRM & Lead Management (`GOS-003`, `GOS-008`)
- **Business Value:** Tracks every enquiry from first chat to repeat visit.
- **Priority:** `P0` · **Dependencies:** `FR-002`
- **Acceptance Criteria:** Upsert by `(tenant_id, e164_phone)`; lead lifecycle (`NEW`..`WON`/`LOST`), tags, notes, follow-up tasks, consent status, source tracking.
- **Test Scenarios:** Repeat WhatsApp message reuses customer record; cross-tenant phone lookup stays isolated.

### FR-008: Consent-Based Broadcasts & Campaign Drafts (`GOS-013`, `GOS-014` — Phase 2)
- **Business Value:** Safe retention messaging and approved ad drafting.
- **Priority:** `P2` · **Dependencies:** `FR-003`, `FR-007`, `CMP-001`
- **Acceptance Criteria:** Strictly excludes opted-out/unconsented contacts at preview & dispatch; shows estimated Meta INR cost before approval; never activates live ad spend automatically.
- **Test Scenarios:** 10 targeted (3 opted-out) -> sends 7; mid-queue `STOP` cancels send; unapproved ad activation returns `403`/`409`.

### FR-009: Basic & Advanced Analytics (`GOS-009` MVP / `GOS-016` Phase 2)
- **Business Value:** Shows real booked revenue and conversion rates, not vanity metrics.
- **Priority:** `P1` (basic) / `P2` (advanced) · **Dependencies:** `FR-006`, `FR-007`
- **Acceptance Criteria:** MVP shows enquiries, leads, confirmed bookings, cancellations, revenue, response time; Phase 2 adds ad-spend attribution (`Direct/Unattributed` bucket never fabricated) and cost breakdowns.
- **Test Scenarios:** Branch manager sees only assigned branch totals; seeded funnel matches exact SQL counts.

### FR-010: Customizable Dashboard (`GOS-017` — Phase 2)
- **Business Value:** Role-tailored views without fragile page-builder complexity.
- **Priority:** `P2` · **Dependencies:** `FR-009`, `UX-001`
- **Acceptance Criteria:** Schema-validated JSON layouts per `(tenant_id, user_id)` / role preset; RBAC hides unauthorized widgets.
- **Test Scenarios:** Widget reorder persists; invalid widget ID rejected (`400`).

### FR-011: Team, Roles & Multi-Branch Access (`GOS-002`)
- **Business Value:** Operational security for multi-staff and multi-branch teams.
- **Priority:** `P0` · **Dependencies:** `FR-002`, `SEC-001`
- **Acceptance Criteria:** RBAC matrix enforcement + branch scoping + immediate revocation support.
- **Test Scenarios:** Branch A manager requesting Branch B bookings receives `403`.

### FR-012: Automation Rules & Reliable Event Delivery (`GOS-013` / Core S6–S8)
- **Business Value:** Automated booking confirmations, reminders, and opt-out handling with retry/DLQ.
- **Priority:** `P1` · **Dependencies:** `NFR-004`, `INT-001`
- **Acceptance Criteria:** Transactional outbox table in PostgreSQL; lightweight in-process/DB polling relay works with **zero external broker**, with optional RabbitMQ adapter when enabled.
- **Test Scenarios:** Rollback domain write emits zero event; failed webhook retries with backoff then logs DLQ entry.

### FR-013: Social Media Publishing Lite (`GOS-015` — Phase 2)
- **Business Value:** Keeps organic content calendar separate from paid ads.
- **Priority:** `P2` · **Dependencies:** `FR-002`
- **Acceptance Criteria:** Separate entity/permissions from paid campaigns; mock adapter in dev.
- **Test Scenarios:** Organic draft never creates spend or ad campaign record.

### FR-014: Usage Metering & Cost Separation (`GOS-013` / Phase 2+)
- **Business Value:** Transparent pass-through economics for messaging and AI.
- **Priority:** `P2` · **Dependencies:** `FR-003`, `AI-003`
- **Acceptance Criteria:** Immutable `usage_ledger` separating OSS platform vs Meta fees, ad spend, and LLM tokens.
- **Test Scenarios:** Webhook retry does not double-meter; quota exhaustion disables AI gracefully (`NFR-007`).

---

## 4. Security, Compliance, Integration, AI, UX & Enterprise Requirements

### Security (`SEC`)
- `SEC-001` (`P0`): OAuth2/OIDC JWT auth (Keycloak optional profile in staging/prod; dev auth stub fail-fast blocked in `prod`).
- `SEC-002` (`P0`): Mandatory logical `tenant_id` isolation + composite FKs + PG RLS in Sprint 11 (`NFR-001`).
- `SEC-003` (`P0`): No committed secrets; AES-256-GCM encryption for stored provider credentials.
- `SEC-004` (`P0`): Constant-time raw-body HMAC-SHA256 verification (`X-Hub-Signature-256`) on webhooks.
- `SEC-005` (`P0`): Bean Validation, parameterized queries, CORS/CSP headers, rate limiting (in-memory dev / Valkey prod optional).
- `SEC-006` (`P0`): Immutable append-only audit logs (`NFR-008`).

### Compliance (`CMP`)
- `CMP-001` (`P0`): Explicit WhatsApp opt-in + instant `STOP` opt-out registry.
- `CMP-002` (`P1`): India DPDP Act 2023 controls (notice, purpose-bound consent, access/erasure workflow, grievance contact).
- `CMP-003` (`P1`): Configurable retention & validated safe media uploads.
- `CMP-004` (`P0`): Official Meta API only; enforce 24h customer service window & approved templates.

### Integration (`INT`)
- `INT-001` (`P0`): Transactional outbox (PostgreSQL polling default; optional RabbitMQ adapter).
- `INT-002` (`P0`): Ports & mock adapters for WhatsApp, Meta Ads, Social, Object Storage, LLM (`NFR-009`).
- `INT-003` (`P0`): OpenAPI 3.1 API-first contracts drafted in `docs/architecture/openapi.yaml`.

### Agentic AI (`AI`)
- `AI-001` (`P1`, `GOS-010`): Agent registry (prompts, autonomy `L0`–`L4`, tool allowlist, token/tool caps).
- `AI-002` (`P1`, `GOS-010`): MCP-compatible `ToolRegistry` with JSON schemas & risk tiers (`READ`, `DRAFT`, `SENSITIVE_MUTATION`).
- `AI-003` (`P1`, `GOS-010`/`011`): `AgentOrchestrator` + pluggable `ModelProvider` (`NFR-006`), timeouts, retries, budgets.
- `AI-004` (`P0`, `GOS-012`): `PolicyEngine` + `ApprovalService` human-in-the-loop gate (`NFR-005`).
- `AI-005` (`P1`, `GOS-012`): Immutable agent run/tool/cost audit logs (`NFR-008`).
- `AI-006` (`P1`, `GOS-011`): Tenant-scoped RAG/memory (`pgvector` optional extension with mandatory `tenant_id` filter).
- `AI-007` (`P0`, `GOS-011`): Prompt-injection delimiters, server-side `tenant_id` injection, output scrubbing, red-team eval suite.

### UX (`UX`) & Enterprise (`ENT`)
- `UX-001` (`P0`, `GOS-009`): Responsive light/dark WCAG AA web app (`apps/web`).
- `UX-002` (`P2`, `GOS-017`): Schema-driven widgets & predefined layouts.
- `UX-003` (`P2`, `GOS-017`): Validated tenant branding (CSS tokens only).
- `ENT-001` (`P3`, `GOS-019`): Agency multi-tenant client switching & rollups.
- `ENT-002` (`P3`, `GOS-020`): Enterprise SSO/SCIM via Keycloak.
- `ENT-003` (`P3`, `GOS-020`): Dedicated DB/schema siloed tenant routing option.
