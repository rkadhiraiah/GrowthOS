# GrowthOS

**AI-native, multi-tenant, open-source-first SaaS platform** enabling businesses to acquire leads, converse over official WhatsApp Business channels, manage customers and service catalogues, book appointments deterministically, and run **human-approved AI agents** — with **zero customer app install** and **₹0 mandatory software/cloud costs during MVP**.

> **Current Stage:** Sprint 11 Complete & Locally Verified on `feature/sprint-11-production-readiness` (**64/64** backend incl. PG 17 Testcontainers `V1`–`V9` & `SEC-S11-08` fix, **18/18** frontend Vitest, **9/9** Playwright Chromium E2E, 20-user load benchmark all `0%` errors, verified backup/restore drill, live Nginx header-overwrite verified, OpenAPI 0 errors, dev + staging Compose valid) — Security, Performance & Production Readiness (`NFR-010`).
> See [sprints.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/roadmap/sprints.md), [production-readiness.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/devops/production-readiness.md), and [performance-baseline.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/development/performance-baseline.md).

---

## Hardware & Cost Guardrails
- **Dev machine baseline:** Intel Core i5-12500H · **16 GB RAM** · **50 GB available storage**
- **Default local stack:** **PostgreSQL + `pgvector` only** (`mem_limit: 512m`) + native backend (`-Xmx512m`) & frontend (`apps/web`).
- **Optional profiles** (enable on demand, never all at once): `cache` (Valkey), `broker` (RabbitMQ), `auth` (Keycloak), `storage` (SeaweedFS, Apache-2.0 — replaces EOL MinIO), `observability` (Prometheus + Grafana), `ai` (Ollama).
- **Zero paid APIs required locally:** Mock adapters for WhatsApp, Meta Ads, Social, and LLM (`NFR-009`).
- **Cost honesty:** External Meta WhatsApp messaging fees, Meta ad spend, and cloud LLM APIs are **not free** in production and are always separated from open-source software costs.

## Repository Structure

```text
GrowthOS/
├── apps/web/                 # React 19 + TypeScript + Vite 6 + Tailwind v4 + TanStack Query + Vitest
├── services/backend/         # Spring Boot 4.0.7 + Spring Modulith 2.0.10 + Flyway + Springdoc 3.1.1
├── infrastructure/           # docker/ (lightweight Compose), ci/, monitoring/, deployment/
├── docs/                     # assessment, product, market, architecture, security, development, devops, roadmap
├── tests/e2e/                # Playwright Chromium E2E tests (sprint4-crm.spec.ts)
├── .github/                  # pull_request_template.md & workflows/ci.yml
├── README.md
└── .gitignore
```

## Quick Start

```powershell
# 1. Start PostgreSQL + pgvector (once Docker Desktop/Engine is installed)
Copy-Item infrastructure/docker/.env.example infrastructure/docker/.env
docker compose -f infrastructure/docker/docker-compose.yml --env-file infrastructure/docker/.env up -d

# 2. Run Spring Boot backend (with PostgreSQL: profile=dev; without Docker yet: profile=nodb)
$env:JAVA_HOME = "C:\Program Files\Java\jdk-25.0.4.1"
mvn -f services/backend/pom.xml spring-boot:run -Dspring-boot.run.profiles=nodb -Dspring-boot.run.jvmArguments="-Xms128m -Xmx512m"

# 3. Run React frontend
cd apps/web
npm install
npm run dev
```

- Dashboard: `http://localhost:5173`
- Backend health API: `http://localhost:8080/api/v1/health` · Actuator: `http://localhost:8080/actuator/health`
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- Full setup & troubleshooting: [local-setup.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/development/local-setup.md) · [resource-allocation.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/development/resource-allocation.md)

## Documentation Map

| Area | Key Documents |
| :--- | :--- |
| **Assessment** | [repository-assessment.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/assessment/repository-assessment.md) |
| **Product** | [vision.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/product/vision.md) · [prd.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/product/prd.md) · [mvp-scope.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/product/mvp-scope.md) · [requirements.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/product/requirements.md) · [personas.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/product/personas.md) · [user-journeys.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/product/user-journeys.md) |
| **Market** | [competitors.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/market/competitors.md) · [opportunities.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/market/opportunities.md) · [validation-plan.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/market/validation-plan.md) |
| **Architecture** | [system-overview.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/system-overview.md) · [hardware-aware-architecture.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/hardware-aware-architecture.md) · [modules.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/modules.md) · [database.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/database.md) · [api-contracts.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/api-contracts.md) · [openapi.yaml](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/openapi.yaml) · [whatsapp-integration.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/whatsapp-integration.md) · [booking-engine.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/booking-engine.md) · [agent-runtime.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/agent-runtime.md) · [agentic-ai.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/agentic-ai.md) · [integrations.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/integrations.md) · [ADRs](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/decisions/README.md) |
| **Security** | [threat-model.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/security/threat-model.md) · [tenant-isolation.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/security/tenant-isolation.md) · [messaging-consent.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/security/messaging-consent.md) · [agent-tool-authorization.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/security/agent-tool-authorization.md) · [compliance.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/security/compliance.md) |
| **Development** | [local-setup.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/development/local-setup.md) · [resource-allocation.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/development/resource-allocation.md) · [standards.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/development/standards.md) · [testing.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/development/testing.md) |
| **DevOps** | [ci-cd.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/devops/ci-cd.md) · [deployment.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/devops/deployment.md) · [zero-cost-deployment.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/devops/zero-cost-deployment.md) · [backup-restore.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/devops/backup-restore.md) · [monitoring.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/devops/monitoring.md) |
| **Roadmap** | [sprints.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/roadmap/sprints.md) · [backlog.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/roadmap/backlog.md) · [release-plan.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/roadmap/release-plan.md) |
