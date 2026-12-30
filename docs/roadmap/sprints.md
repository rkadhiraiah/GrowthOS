# GrowthOS — 12-Sprint Roadmap

**Document Status:** Approved Baseline v1.1  
**Date:** 2026-12-27  
**Cadence:** 2-week sprints (24 weeks)  

## Canonical Sprint Schedule

| Sprint | Focus | Expected Result | Scope / Feature Refs |
| :---: | :--- | :--- | :--- |
| **1** | **Discovery, requirements, architecture** | **Approved development foundation *(Complete)*** | Docs, PRD, `GOS-001`–`020`, `NFR-001`–`010`, OpenAPI draft, Compose, Sprint 2 backlog |
| **2** | **Project setup and infrastructure** | **Complete & Verified** | PG17 healthy (`49 MiB`), Flyway `V1` applied & inspected, 12/12 backend (incl. Testcontainers), 2/2 frontend, live Vite proxy & CORS verified |
| **3** | **Authentication and tenants** | **Complete & Verified** | Spring Security (BCrypt, HTTP-only session, SPA CSRF), Flyway `V2`, onboarding, RBAC, anti-escalation, cross-tenant `403` + audit, React Auth/Workspace UI (17/17 backend, 3/3 frontend) |
| **4** | **CRM and lead management** | **Complete & Verified** | Flyway `V3` (composite tenant FKs), Customers/Notes/Leads/Pipeline/Assignments/Analytics APIs, RBAC, React CRM views, Testcontainers E2E + unit + frontend tests |
| **5** | **WhatsApp messaging** | **Complete & Verified** | Flyway `V4` (8 tables w/ composite FKs & idempotency), `MockWhatsAppAdapter` + `MetaWhatsAppAdapter`, HMAC-SHA256 webhook verification, CRM `CrmMessagingPort`, consent & `STOP` opt-out suppression, 24h window/template guards, domain events, React inbox/settings/consent UI (**33/33 backend, 11/11 frontend**) |
| **6** | **Service and booking engine** | **Complete & Verified** | Flyway `V5` (11 tables + `btree_gist` exclusion constraint), Service Catalogue, Resources/Availability/Time-Off, DST-aware `SlotGenerator`, GiST concurrency-safe Bookings, decoupled `BookingEvents` -> WhatsApp mock notifications, React Services & Bookings UI (**37/37 backend, 13/13 frontend**) |
| **7** | **Agentic AI foundation** | **Complete & Verified** | Flyway `V6` (7 tables), `AgentGateway`/`Registry`/`Orchestrator`/`PolicyEngine`/`ToolExecutor`/`ApprovalService`/`Memory`/`Usage`/`Eval`, `MockModelProvider`, Booking Agent via `BookingAgentPort`, SHA-256 tamper/replay guards, React AI Agents UI (**42/42 backend, 15/15 frontend**) |
| **8** | **Broadcasts and automation** | **Complete & Verified** | Flyway `V7` (10 tables), `BroadcastCampaign`/`Segment`/`ConsentEligibility`/`Approval`/`Scheduler`/`DispatchWorker` (`FOR UPDATE SKIP LOCKED`)/`RetryPolicy`/`DeadLetter`/`Analytics`, `WorkflowDefinition`/`Execution` (post-commit), React Broadcasts & Automation UI (**47/47 backend incl. Testcontainers, 16/16 frontend, 7/7 Playwright E2E**) (`GOS-013`, `NFR-004`) |
| **9** | **Meta advertising integration** | **Complete & Verified** | Flyway `V8` (11 tables incl. separate `social_post_drafts`), `MockMetaAdsAdapter`/`MetaCloudAdsAdapter` (live-spend disabled), SHA-256 ad approvals, idempotent sync, deterministic `AttributionService` (`BookingEvents` → `conversion_events`), currency-separated CTR/CPC/CPL/CPB/ROAS analytics, `AdsAgentPort` (draft-only), React Meta Ads & Attribution UI (**52/52 backend incl. Testcontainers, 17/17 frontend, 8/8 Playwright E2E**) (`GOS-014`, `GOS-015`) |
| **10** | **Analytics and configurable UI** | **Complete & Verified** | Flyway `V9` (6 tables + 4 seeded templates), 6 read-only module analytics ports, `AnalyticsQuery`/`Aggregation`/`PeriodResolver`/`Authorization`, `WidgetRegistry`, `DashboardService` (optimistic locking, RBAC visibility), formula-safe CSV `ReportExportService`, read-only `AnalyticsAgentPort`, React Unified Dashboard UI (**56/56 backend incl. Testcontainers, 18/18 frontend, 9/9 Playwright E2E**) (`GOS-009`, `GOS-016`, `GOS-017`) |
| **11** | **Security, testing, performance** | **Complete & Locally Verified** | Rate limiting (`ApiRateLimitFilter` + `TrustedClientIpResolver` fixing `SEC-S11-08`), Nginx header sanitization, CSP/Permissions-Policy, `prod` hardening, JSON logging, staging Compose + Dockerfile, backup/restore/rollback scripts (initdb race fixed & verified), CI hardening, 20-user benchmark + `EXPLAIN (ANALYZE, BUFFERS)` (**64/64 backend, 18/18 frontend, 9/9 Playwright E2E**) (`NFR-010`). PG RLS & DPDP automation deferred post-MVP. |
| **12** | **Pilot deployment and feedback** | **Edge-Case Hardened · Pilot Pending (`0/5`)** | `v1.0.0-rc.1` merged (PR #10) + Edge-Case/Failure-Recovery/Security Regression Cycle completed (**5 P0 defects fixed**: `DEF-EC-01`–`05`; **72/72 backend, 18/18 frontend, 11/11 Playwright E2E**, populated DR parity `14,12,10,6,3,173,9`, DB pause `503->200 UP`). External 5-business pilot execution pending. |

---

## Detailed Sprint 1 Exit Checklist (Verified)

| Task | Priority | Status | Deliverable |
| :--- | :---: | :---: | :--- |
| Inspect existing repository | `P0` | Done | [repository-assessment.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/assessment/repository-assessment.md) |
| Create product vision | `P0` | Done | [vision.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/product/vision.md) |
| Create PRD | `P0` | Done | [prd.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/product/prd.md), [requirements.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/product/requirements.md) |
| Competitor analysis | `P0` | Done | [competitors.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/market/competitors.md) |
| Define MVP (`GOS-001`–`020`) | `P0` | Done | [mvp-scope.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/product/mvp-scope.md) |
| Architecture design (3-engine + hardware-aware) | `P0` | Done | [system-overview.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/system-overview.md), [modules.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/modules.md), [hardware-aware-architecture.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/hardware-aware-architecture.md) |
| Database design | `P0` | Done | [database.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/database.md) |
| API design (OpenAPI draft) | `P0` | Done | [api-contracts.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/api-contracts.md), [openapi.yaml](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/openapi.yaml) |
| Agent architecture | `P0` | Done | [agentic-ai.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/agentic-ai.md) |
| Security threat model | `P0` | Done | [threat-model.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/security/threat-model.md), [tenant-isolation.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/security/tenant-isolation.md), [compliance.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/security/compliance.md) |
| CI/CD design | `P1` | Done | [ci-cd.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/devops/ci-cd.md) |
| Local environment & resource design | `P1` | Done | [docker-compose.yml](file:///c:/Users/Kadhi/Downloads/GrowthOs/infrastructure/docker/docker-compose.yml), [local-setup.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/development/local-setup.md), [resource-allocation.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/development/resource-allocation.md), [zero-cost-deployment.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/devops/zero-cost-deployment.md), [backup-restore.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/devops/backup-restore.md) |
| Sprint 2 backlog | `P1` | Done | [backlog.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/roadmap/backlog.md) |

## Sprint 2 Definition of Done (Verified 2026-12-27)
- `infrastructure/docker/docker-compose.yml` validated (`docker compose config --quiet`); `growthos-postgres` (`pgvector/pgvector:pg17`, PG 17.12) healthy at `127.0.0.1:5432` (~49 MiB / 512 MiB cap).
- `services/backend/` builds and passes **12/12** tests (including `ModularityTests` and Testcontainers PostgreSQL `FlywayMigrationIntegrationTest`); live `dev` profile migrated Flyway `V1` (`success=t`, 6 tables, 13 indexes, 15 constraints) and serves `/api/v1/health`, `/actuator/health` (`db`/`readiness`/`liveness` UP), and `/v3/api-docs` (`200`).
- `apps/web/` passes `typecheck`, **2/2** Vitest tests, production `vite build`, CORS, and live Vite proxy (`127.0.0.1:5173/api/v1/health` -> `127.0.0.1:8080`).
- Root cause caught & fixed: enforced JVM UTC timezone in `GrowthOsApplication` to avoid Windows legacy `Asia/Calcutta` rejection on PostgreSQL 17.
- Note: `.github/workflows/ci.yml` validated syntactically; remote GitHub Actions run awaits authorization to commit/push.
