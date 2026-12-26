# GrowthOS — Product Requirements Document (PRD)

**Document Status:** Approved Baseline v1.1  
**Date:** 2026-12-27  
**Repository:** `https://github.com/rkadhiraiah/GrowthOS.git`  
**Owner:** CPO / Product Management / Solution Architecture  

---

## 1. Executive Summary & Vision

**GrowthOS** is an AI-native, multi-tenant, open-source-first SaaS platform enabling service businesses to acquire leads, converse over official WhatsApp Business channels, manage customers & service catalogues, confirm appointments deterministically, and use **human-approved AI agents** — with **zero customer app install** and **zero mandatory paid software/cloud costs during MVP**.

See [vision.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/product/vision.md).

## 2. MVP Feature Scope (`GOS-001` – `GOS-020`)

- **MVP (`Yes`):** `GOS-001` Multi-tenant onboarding, `GOS-002` Auth & authz, `GOS-003` Customer CRM, `GOS-004` WhatsApp Business integration, `GOS-005` Shared inbox, `GOS-006` Service catalogue, `GOS-007` Appointment booking, `GOS-008` Lead management, `GOS-009` Basic analytics dashboard, `GOS-010` Agent registry & tool interfaces, `GOS-011` AI-assisted booking, `GOS-012` Human approval system.
- **Phase 2:** `GOS-013` Consent-based bulk messaging, `GOS-014` FB/IG ads, `GOS-015` Social publishing, `GOS-016` Advanced marketing analytics, `GOS-017` Customizable dashboard, `GOS-018` Multi-agent orchestration.
- **Phase 3:** `GOS-019` Agency management, `GOS-020` Enterprise customization.

Full matrix: [mvp-scope.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/product/mvp-scope.md).

## 3. Canonical Non-Functional Requirements (`NFR-001` – `NFR-010`)

Full acceptance criteria & test scenarios live in [requirements.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/product/requirements.md):
- `NFR-001`: No unauthorized cross-tenant access.
- `NFR-002`: External webhook processing must be idempotent.
- `NFR-003`: Concurrent bookings must not double-book a slot.
- `NFR-004`: External integrations must have retry and failure-handling policies.
- `NFR-005`: Sensitive agent actions must require authorization.
- `NFR-006`: AI models must be replaceable.
- `NFR-007`: Core business functions must work without AI.
- `NFR-008`: All significant business and agent actions must be auditable.
- `NFR-009`: Local development must work with mock external integrations.
- `NFR-010`: CI/CD must validate security, tests, and builds.

## 4. Hardware, Cost & Platform Constraints

- **Development machine baseline:** Intel Core i5-12500H, **16 GB RAM**, **50 GB available storage**.
- **Target MVP budget:** ₹0 software licensing, ₹0 cloud hosting during MVP (local/free-tier), zero mandatory paid APIs for dev (mock adapters).
- **Important:** Never assume Meta WhatsApp messaging, Meta advertising, or commercial LLM APIs are free in production. Cost layers are strictly separated.
- **Lightweight default stack:** PostgreSQL (`pgvector`), modular Spring Boot monolith, React SPA. Caching (Valkey), broker (RabbitMQ), IAM (Keycloak), S3 storage, observability (Prometheus/Grafana), and Ollama are **optional profiles**, never all running simultaneously on the dev laptop. No Kubernetes for MVP.

## 5. 12-Sprint Summary

| Sprint | Focus | Expected Result |
| :---: | :--- | :--- |
| 1 | Discovery, requirements, architecture | **Approved development foundation (Current)** |
| 2 | Project setup and infrastructure | Running frontend and backend |
| 3 | Authentication and tenants | Secure business onboarding |
| 4 | CRM and lead management | Working customer records |
| 5 | WhatsApp messaging | Working conversations |
| 6 | Service and booking engine | End-to-end booking workflow |
| 7 | Agentic AI foundation | Authorized agent tool execution |
| 8 | Broadcasts and automation | Consent-based messaging workflows |
| 9 | Meta advertising integration | Campaign visibility and management |
| 10 | Analytics and configurable UI | Unified business dashboard |
| 11 | Security, testing, performance | Release candidate |
| 12 | Pilot deployment and feedback | Validated MVP |

See [sprints.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/roadmap/sprints.md) and [backlog.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/roadmap/backlog.md).

## 6. Success Metrics & Key Risks

- **North Star:** Confirmed bookings attributed via GrowthOS per active business per month.
- **Guardrails:** 0 cross-tenant leaks, 0 double bookings, 0 unconsented marketing sends, 0 unapproved ad spend or `L2+` AI mutations.
- **Top Risks:** Local `docker` not yet installed on dev workstation; Meta Business verification/template lead time; MinIO community EOL (`ADR-0004`); DPDP Act 2023 legal review prior to public launch; free-tier sleep/disk limits on zero-cost cloud hosts.

## 7. Related Documents

- [personas.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/product/personas.md) · [user-journeys.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/product/user-journeys.md)
- [competitors.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/market/competitors.md) · [opportunities.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/market/opportunities.md) · [validation-plan.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/market/validation-plan.md)
- [api-contracts.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/api-contracts.md) · [openapi.yaml](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/openapi.yaml)
- [hardware-aware-architecture.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/hardware-aware-architecture.md) · [zero-cost-deployment.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/devops/zero-cost-deployment.md)
