# GrowthOS — MVP Scope Definition (`GOS-001` to `GOS-020`)

**Document Status:** Approved Baseline v1.1  
**Date:** 2026-12-27  
**Target Beachhead:** Appointment-based service businesses in India (1–5 branches)  
**Budget Baseline:** ₹0 software licenses · ₹0 cloud hosting during MVP (local/free-tier) · mock external APIs for dev

---

## 1. Canonical Feature Scope Matrix

| ID | Feature | MVP / Phase | Notes & Dev Strategy |
| :--- | :--- | :---: | :--- |
| `GOS-001` | Multi-tenant business onboarding | **Yes (MVP)** | Isolated `tenant_id` workspace, default branch, timezone, currency, onboarding checklist. |
| `GOS-002` | Authentication and authorization | **Yes (MVP)** | Spring Security OAuth2/OIDC + RBAC + branch scope; lightweight dev auth profile strictly blocked in `prod`; Keycloak optional profile. |
| `GOS-003` | Customer CRM | **Yes (MVP)** | Unified customer profiles, `(tenant_id, e164_phone)`, consent ledger, tags, notes, history. |
| `GOS-004` | WhatsApp Business integration | **Yes (MVP)** | Official Cloud API port + HMAC raw-body check + idempotent webhooks; `MockWhatsAppAdapter` default in local dev. |
| `GOS-005` | Shared messaging inbox | **Yes (MVP)** | Threaded conversations, 24h service window guard, assignment, internal notes, status, AI handoff. |
| `GOS-006` | Service catalogue | **Yes (MVP)** | Categories, services, pricing (minor units), duration, buffers, capacity, branch availability rules. |
| `GOS-007` | Appointment booking | **Yes (MVP)** | Real-time slot check, atomic double-booking prevention (`NFR-003`), confirm/reschedule/cancel, deterministic WhatsApp flow. |
| `GOS-008` | Lead management | **Yes (MVP)** | Pipeline stages (`NEW`->`CONTACTED`->`QUALIFIED`->`BOOKED`->`WON`->`LOST`), source tracking, follow-up tasks. |
| `GOS-009` | Basic analytics dashboard | **Yes (MVP)** | Enquiries, leads, confirmed bookings, completed revenue, response time, channel breakdown (basic fixed responsive layout in MVP). |
| `GOS-010` | Agent registry and tool interfaces | **Yes (MVP)** | `AgentRegistry`, MCP-compatible `ToolRegistry`/`ToolExecutor`, `PolicyEngine`, `ModelProvider` abstraction (Mock + optional Ollama/cloud). |
| `GOS-011` | AI-assisted booking | **Yes (MVP)** | Free-text intent/slot assistance invoking deterministic booking tools; core booking works completely without AI (`NFR-007`). |
| `GOS-012` | Human approval system | **Yes (MVP)** | `ApprovalService` queue gating sensitive/mutating agent actions (`NFR-005`), expiry, approver role, immutable audit log (`NFR-008`). |
| `GOS-013` | Consent-based bulk messaging | **Phase 2** | Scheduled template broadcasts, strict opt-in filter, instant `STOP` cancellation, Meta fee estimator, approval gate. |
| `GOS-014` | Facebook/Instagram advertising | **Phase 2** | Meta Marketing API read/draft + mock adapter + spend approval gate + `ctwa_clid` campaign attribution. |
| `GOS-015` | Social media publishing | **Phase 2** | Organic post calendar & draft scheduler strictly separated from paid advertising. |
| `GOS-016` | Advanced marketing analytics | **Phase 2** | Full spend->lead->booking->revenue ROAS/CAC funnels, cohort retention, CSV/scheduled exports. |
| `GOS-017` | Customizable dashboard | **Phase 2** | Schema-driven drag/reorder widget layouts, role presets, custom fields UI, tenant branding customization. |
| `GOS-018` | Multi-agent orchestration | **Phase 2** | Coordinated multi-step `L3`/`L4` workflows across Sales, Marketing, Follow-up, Workflow & UI Personalization agents. |
| `GOS-019` | Agency management | **Phase 3** | Multi-tenant client switching, agency rollups, white-label reporting, client onboarding templates. |
| `GOS-020` | Enterprise customization | **Phase 3** | Enterprise SSO/SCIM, dedicated DB/schema tier option, regional residency, custom SLAs/ERP connectors. |

## 2. Explicit MVP Exclusions
- Unofficial WhatsApp Web scraping or automated browser messaging.
- Paid live cloud hosting or paid API subscriptions required to develop/demo the MVP.
- Kubernetes, premature microservices, or mandatory running of heavy optional containers (RabbitMQ, Valkey, Keycloak, Grafana, Ollama) simultaneously on 16 GB dev laptops.
- Unrestricted drag-and-drop page builder.
- Automated live ad spend execution without explicit human authorization.
- Standalone consumer mobile apps (zero-app messaging experience only).

## 3. MVP Core Vertical Slice
> **Business Onboarding (`GOS-001`/`002`) -> Customer/Lead Record (`GOS-003`/`008`) -> WhatsApp Enquiry & Shared Inbox (`GOS-004`/`005`) -> Service Catalogue & Slot Check (`GOS-006`) -> Concurrency-Safe Booking (`GOS-007`) -> AI-Assisted Draft w/ Human Approval (`GOS-010`/`011`/`012`) -> Basic Analytics Dashboard (`GOS-009`)**
