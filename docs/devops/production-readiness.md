# GrowthOS Production Readiness Guide (Sprint 11)

## Runtime Footprint (16 GB RAM Target)
- `postgres` (`pgvector/pgvector:pg17`): `mem_limit: 512m`, `cpus: 1.0`
- `backend` (Eclipse Temurin 21 JRE Alpine, non-root `growthos`): `-Xms128m -Xmx512m`, `mem_limit: 512m`, `cpus: 1.0`, `stop_grace_period: 20s`
- `web` (`nginx:1.27-alpine` serving `apps/web/dist`): `mem_limit: 128m`, `cpus: 0.5`
- Total staging cap: **~1.15 GB RAM** (leaves generous headroom on a 16 GB machine).

## Health & Observability
- `GET /api/v1/health` — application summary, adapter modes, `X-Correlation-Id`.
- `GET /actuator/health/liveness` & `/actuator/health/readiness` — Kubernetes/Compose probes (`show-details: never`).
- `GET /actuator/metrics` — JVM heap, CPU, HTTP latency, HikariCP pool, `growthos.security.rate_limited`.
- Structured JSON logs active automatically under `prod` and `staging` profiles (`logback-spring.xml`).

## Backup, Recovery & Rollback
- Backup: `infrastructure/scripts/backup-db.ps1` (`pg_dump -Fc` + SHA-256 manifest, 7-backup retention).
- Isolated Restore Verify: `infrastructure/scripts/restore-verify.ps1` (verifies SHA-256, restores into ephemeral PG 17, checks `flyway_schema_history` + `tenants`, removes temp container).
- Rollback: `infrastructure/scripts/rollback-staging.ps1` (swaps backend image tag cleanly; **note:** does not revert Flyway migrations automatically — keep migrations backward-compatible).

## Externalized Production Secrets Required
- `POSTGRES_PASSWORD`
- `GROWTHOS_ENCRYPTION_KEY` (32-byte base64 or strong passphrase; backend refuses `prod` startup if blank)
- `FRONTEND_ORIGIN` (HTTPS origin for CORS)
- Live Meta/WhatsApp credentials only after explicit business sign-off and app review.
