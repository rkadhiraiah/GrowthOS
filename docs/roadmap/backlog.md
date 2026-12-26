# GrowthOS — Prioritized Product Backlog

**Document Status:** Approved Baseline v1.1  
**Date:** 2026-12-27  
**Sizing:** `S` (1–2 days) · `M` (3–5 days) · `L` (1–2 weeks)

---

## Sprint 2 Backlog — Project Setup & Infrastructure (Implementable Stories)

*Prerequisite before executing Sprint 2: install Docker Engine / Desktop (or Podman) and verify exact JDK version (Java 21 or 25 LTS) on the dev machine.*

| Story ID | Priority | Size | Story & Technical Scope | Dependencies | Acceptance Criteria |
| :--- | :---: | :---: | :--- | :--- | :--- |
| **`S2-01`** | `P0` | `S` | **Verify local toolchain & lightweight PG stack:** Confirm JDK version, start `infrastructure/docker/docker-compose.yml` (default PG + `pgvector` only, 512m cap), verify `docker stats` & healthcheck. | Docker installed | `pg_isready` healthy; RAM <= 512 MB; `.env` untracked. |
| **`S2-02`** | `P0` | `M` | **Scaffold Spring Boot backend (`services/backend/`):** Maven `pom.xml` (Spring Boot 4.2, Spring Modulith 2.2, Spring Security, Data JPA, Flyway, PostgreSQL driver, Actuator, Springdoc OpenAPI, Validation, RFC 9457 ProblemDetail). Configure `application.yml`, `dev`, `test`, `prod` profiles w/ `-Xmx512m` default note. | `S2-01` | `mvn test` passes; `/actuator/health` returns `UP`; Swagger UI loads. |
| **`S2-03`** | `P0` | `S` | **Create 11 canonical modules & Modulith boundary test:** Empty `package-info.java`/API stubs for `identity`, `tenant`, `business`, `crm`, `messaging`, `booking`, `campaign`, `analytics`, `automation`, `agent`, `shared` + `ApplicationModules.verify()` test. | `S2-02` | `ApplicationModules.verify()` passes with zero cyclic/illegal dependencies. |
| **`S2-04`** | `P0` | `S` | **Add `shared` cross-cutting foundations:** `TenantContextHolder` (clears in `finally`), correlation-ID MDC logging filter (no PII), global ProblemDetail handler, startup fail-fast guard blocking `dev` auth/mocks when `prod` active (`NFR-001`, `NFR-009`). | `S2-02` | Unit tests confirm context cleanup, ProblemDetail JSON shape, and `prod` guard failure. |
| **`S2-05`** | `P0` | `S` | **Add Flyway `V1` baseline & migration test:** `V1__init_tenant_identity_audit.sql` (`tenants`, `branches`, `users`, `memberships`, `audit_logs`) + Testcontainers PostgreSQL migration verification (`NFR-008`). | `S2-01`, `S2-02` | Clean migration runs from empty PG; composite `(tenant_id, id)` constraints enforced. |
| **`S2-06`** | `P0` | `M` | **Scaffold React frontend (`apps/web/`):** React 19, TypeScript (`strict`), Vite 8, Tailwind v4, shadcn/ui, TanStack Query 5, light/dark toggle, responsive sidebar shell matching planned routes, API health indicator calling `/actuator/health`. | Node/npm | `npm run build` & `tsc --noEmit` succeed; renders cleanly at 390px and 1440px. |
| **`S2-07`** | `P1` | `S` | **Set up `tests/e2e/` & Playwright smoke test:** Verify shell loads, theme toggles, and backend health badge shows `UP`. | `S2-02`, `S2-06` | Playwright smoke test passes locally. |
| **`S2-08`** | `P0` | `S` | **Add CI workflow (`.github/workflows/ci.yml`):** Secret scan, backend lint + unit + Modulith + Testcontainers, frontend lint + typecheck + build (`NFR-010`). | `S2-02`, `S2-06` | Valid YAML; fails on failing test or committed secret. |

---

## Downstream Sprint Backlog Summary (Sprints 3–12)

| Sprint | Priority | Planned Deliverables (`GOS` / `NFR` Mapping) |
| :---: | :---: | :--- |
| **S3** | `P0` | Registration, OIDC/Keycloak optional profile + dev JWT, tenant/branch onboarding, RBAC, audit logs (`GOS-001`, `GOS-002`, `NFR-001`, `NFR-008`) |
| **S4** | `P0` | Customers, leads pipeline, activities, explicit opt-in/opt-out consent ledger (`GOS-003`, `GOS-008`, `CMP-001`) |
| **S5** | `P0` | `WhatsAppChannelPort`, `MockWhatsAppAdapter` + simulator, Cloud API HMAC verifier, 24h window guard, Shared Inbox UI (`GOS-004`, `GOS-005`, `NFR-002`, `NFR-009`) |
| **S6** | `P0` | Service catalogue, availability rules, concurrency-safe bookings (`NFR-003`), PG outbox + deterministic WhatsApp booking flow (`GOS-006`, `GOS-007`, `NFR-007`) |
| **S7** | `P0`/`P1` | `AgentRegistry`, MCP `ToolRegistry`/`Executor`, `ModelProvider` (`NFR-006`), `PolicyEngine`, `ApprovalService` (`NFR-005`), AI-assisted booking (`GOS-010`–`012`) |
| **S8** | `P2` | Consent-based bulk broadcasts, rate-card estimator, retry/DLQ automation workflows (`GOS-013`, `NFR-004`) |
| **S9** | `P2` | Meta ads mock/read/draft + spend approval gate + attribution + organic social calendar (`GOS-014`, `GOS-015`) |
| **S10** | `P1`/`P2` | Basic analytics dashboard (`GOS-009`), advanced marketing funnels (`GOS-016`), customizable widget dashboard (`GOS-017`) |
| **S11** | `P0`/`P1` | PG RLS defense-in-depth, DPDP export/erasure, optional Prometheus/Grafana check, k6 load test, backup/restore drill, CVE scan (`NFR-010`) |
| **S12** | `P0` | Full Playwright E2E, pilot seed script, free-tier/low-cost staging deploy, pilot onboarding & v1.0 release approval |

## Phase 3 Parking Lot
- `GOS-018`: Multi-agent orchestration (`L3`/`L4` approved multi-step workflows)
- `GOS-019`: Agency management (multi-tenant switcher, white-label reports)
- `GOS-020`: Enterprise customization (SSO/SCIM, dedicated DB tier, SLAs)
