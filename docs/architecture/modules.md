# GrowthOS — Modular Structure & Canonical Repository Layout

**Document Status:** Approved Baseline v1.1  
**Date:** 2026-12-27  

---

## 1. Canonical Repository Structure

*Application source directories (`apps/`, `services/`, `tests/e2e/`) are scaffolded starting in **Sprint 2**. Documentation and lightweight Docker baseline live here in **Sprint 1**.*

```text
GrowthOS/
├── apps/
│   └── web/                                 # React 19 + TypeScript + Vite 8 + Tailwind v4 + shadcn/ui
│       ├── src/app/                         # Router, TanStack Query, Auth, Theme
│       ├── src/components/                  # Reusable UI primitives & layout shell
│       ├── src/features/                    # Vertical slices matching backend modules
│       └── src/lib/                         # OpenAPI-typed client, formatters, schemas
│
├── services/
│   └── backend/                             # Spring Boot 4.2 + Spring Modulith 2.2 modular monolith
│       ├── pom.xml
│       └── src/
│           ├── main/
│           │   ├── java/com/growthos/
│           │   │   ├── identity/            # Engine 1: Users, auth, OIDC/JWT, roles, permissions
│           │   │   ├── tenant/              # Engine 1: Tenant lifecycle, isolation context, plans, quotas
│           │   │   ├── business/            # Engine 1: Business profile, branches, hours, service catalogue
│           │   │   ├── crm/                 # Engine 1: Customers, leads, notes, tasks, consent records
│           │   │   ├── messaging/           # Engine 1: WhatsApp Cloud/Mock, webhooks, inbox, templates
│           │   │   ├── booking/             # Engine 1: Slot availability, bookings, reschedule/cancel
│           │   │   ├── campaign/            # Engine 1 (P2): Broadcasts, Meta ads read/draft, social lite
│           │   │   ├── analytics/           # Engine 1: Basic KPIs (MVP), funnels/attribution (P2)
│           │   │   ├── automation/          # Engine 2: Transactional outbox, rules, retries, DLQ, scheduler
│           │   │   ├── agent/               # Engine 3: Registry, Orchestrator, Policy, Approval, Tools, Memory
│           │   │   └── shared/              # Cross-cutting: TenantContext, Audit, Crypto, Errors, Ports
│           │   └── resources/
│           │       ├── application.yml      # Base config + profile switches
│           │       ├── application-dev.yml  # Lightweight local + mock adapters (default)
│           │       ├── application-test.yml # Testcontainers / H2-free PG tests + mocks
│           │       ├── application-prod.yml # Strict OIDC, TLS, fail-fast checks
│           │       └── db/migration/        # Flyway V1__*.sql ...
│           └── test/                        # Unit, Modulith verify(), Testcontainers, isolation, AI evals
│
├── infrastructure/
│   ├── docker/                              # Lightweight docker-compose.yml & .env.example
│   ├── ci/                                  # CI helper configs (Woodpecker / Jenkins / scanners)
│   ├── monitoring/                          # Optional Prometheus & Grafana configs
│   └── deployment/                          # Zero-cost / VPS / reverse-proxy deployment templates
│
├── docs/
│   ├── assessment/                          # Phase 0 repository & workstation assessment
│   ├── product/                             # Vision, PRD, personas, journeys, requirements, MVP scope
│   ├── market/                              # Competitor analysis, opportunities, validation plan
│   ├── architecture/                        # System, modules, DB, OpenAPI, hardware-aware, AI, ADRs
│   ├── security/                            # Threat model, tenant isolation, compliance
│   ├── development/                         # Standards, local setup, resource allocation, testing
│   ├── devops/                              # CI/CD, deployment, zero-cost options, backup, monitoring
│   └── roadmap/                             # 12-sprint roadmap, backlog (incl. Sprint 2), release plan
│
├── tests/
│   └── e2e/                                 # Playwright end-to-end suites
│
├── .github/                                 # GitHub PR template & CI workflow definitions
├── README.md
└── .gitignore
```

---

## 2. Backend Module Dependency Rules (Enforced by Spring Modulith)

Each module exposes its public contract via its root package or `api` subpackage. Other modules **never** import internal JPA entities, repositories, or adapter classes.

| Module | Engine | Allowed Dependencies | Key Responsibilities |
| :--- | :---: | :--- | :--- |
| `shared` | Cross-cutting | *(none)* | `TenantContext`, RFC 9457 errors, crypto, audit port, base event interfaces |
| `identity` | 1 (Business) | `shared` | Authentication, RBAC roles, branch scope, membership verification |
| `tenant` | 1 (Business) | `shared`, `identity` | Tenant registration/onboarding, quotas, settings, feature flags |
| `business` | 1 (Business) | `shared`, `tenant` | Business profile, branches, hours, holidays, service categories & catalogue (`GOS-006`) |
| `crm` | 1 (Business) | `shared`, `tenant`, `business` | Customers, leads, consent ledger, notes, tasks (`GOS-003`, `GOS-008`) |
| `messaging` | 1 (Business) | `shared`, `tenant`, `crm` | WhatsApp webhook ingress, 24h guard, shared inbox, mock/cloud adapters (`GOS-004`, `GOS-005`) |
| `booking` | 1 (Business) | `shared`, `tenant`, `business`, `crm` | Slot availability, atomic double-booking locks, booking lifecycle (`GOS-007`) |
| `campaign` | 1 (Business) | `shared`, `tenant`, `crm`, `messaging` | Broadcasts, Meta ads read/draft, social lite *(Phase 2: `GOS-013`–`015`)* |
| `analytics` | 1 (Business) | `shared`, `tenant` *(read queries / event listeners)* | Basic KPIs (`GOS-009`), advanced attribution (`GOS-016`) |
| `automation` | 2 (Automation) | `shared`, `tenant` *(outbox poller + action ports)* | PG transactional outbox (default), optional RabbitMQ adapter, retries, DLQ (`NFR-004`) |
| `agent` | 3 (Agentic AI) | `shared`, `tenant` *(invokes tools via registered ports only)* | `AgentRegistry`, MCP `ToolRegistry`/`Executor`, `PolicyEngine`, `ApprovalService`, `MemoryService` (`GOS-010`–`012`) |

### Anti-Cycle Guarantee
- `booking` never imports `messaging`; it writes a `BookingConfirmed` outbox event consumed by `automation`, which dispatches to `messaging`'s outbound port.
- `agent` never imports repositories from `crm`, `business`, `booking`, or `messaging`. All actions execute through registered, tenant-bound, policy-checked tools.
