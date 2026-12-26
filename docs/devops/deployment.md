# GrowthOS — Deployment & Rollback Architecture

**Document Status:** Approved Baseline v1.1  
**Date:** 2026-12-27  

- For **zero-cost / free-tier MVP options and external API fee warnings**, see [zero-cost-deployment.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/devops/zero-cost-deployment.md).
- For **PostgreSQL backups, encryption, and restore drills**, see [backup-restore.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/devops/backup-restore.md).

## 1. Environment Profiles

| Environment | Spring Profile | Auth & External Adapters | Infra |
| :--- | :--- | :--- | :--- |
| **Local Dev** | `dev` | Dev auth stub (never prod), mock WhatsApp/Ads/Social/AI | Docker Compose PG only (512 MB cap) |
| **Automated Test** | `test` | Test JWT, mock adapters | Testcontainers PG |
| **Staging / Demo** | `staging` | Strict OIDC (or Keycloak), mock or Meta sandbox | Free-tier VM / modest VPS + TLS |
| **Production (Pilot)** | `prod` | Strict OIDC, fail-fast blocks dev/mock beans, live official Meta API | Low-cost VPS / Oracle Always Free ARM + Caddy TLS + off-host backups |

*No Kubernetes for MVP — single OCI-compatible modular monolith scales cleanly for pilot workloads.*

## 2. Release & Rollback Rules
1. Pin immutable container image tags (`<semver>-<git-sha>`, never `:latest` in prod).
2. Inject all secrets via environment variables / secret manager (never commit `.env`).
3. Take an automated `pg_dump` backup before schema-changing releases.
4. Keep Flyway migrations backward-compatible (expand -> migrate -> contract) so app rollback = redeploy previous pinned tag.
5. Verify `/actuator/health/readiness` returns `UP` before switching traffic.
6. Use `GROWTHOS_AI_ENABLED=false` kill switch for instant fallback to deterministic core (`NFR-007`).
