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

## Security & Container Scanning (Verified Clean — 2026-12-30)
- CI workflow (`.github/workflows/ci.yml`) runs **`container-scan`** using `aquasecurity/trivy-action@0.33.1` (`severity: HIGH,CRITICAL`, `ignore-unfixed: true`, `exit-code: "1"`).
- **Remediation completed on `fix/pilot-reliability-security`:**
  - Upgraded `spring-boot-starter-parent` `4.0.7` → **`4.0.11`** (Spring Framework `7.0.12`, Spring Security `7.0.10`, Tomcat `11.0.30`, PostgreSQL JDBC `42.7.15`, Jackson 2 `2.21.9`, Jackson 3 `3.1.9`).
  - Added `apk update && apk upgrade --no-cache` in `infrastructure/docker/Dockerfile.backend` (upgraded 13 Alpine packages incl. `busybox` `1.37.0-r35`, `openssl`/`libcrypto3`/`libssl3` `3.5.10-r0`, `sqlite-libs` `3.54.1-r1`).
- **Verified Trivy Re-Scan (`growthos-backend:1.0.0-rc.1-patched`, `2026-12-30`):**
  - `alpine 3.24.4`: `19 HIGH` → **`0`**
  - `app/app.jar`: `10 CRITICAL + 14 HIGH` → **`0`**
  - Exit code: **`TRIVY_EXIT=0`** (`--severity HIGH,CRITICAL --ignore-unfixed --exit-code 1`).
- HTTPS pilot stack: `infrastructure/docker/docker-compose.pilot-https.yml` + `infrastructure/docker/nginx.https.conf` (`TLSv1.2`/`TLSv1.3`, HTTP `301`, HSTS, `Secure; HttpOnly; SameSite=Lax`, zero exposed backend/PG ports, `SPRING_PROFILES_ACTIVE=staging` for mock-mode safety).

## Externalized Production Secrets Required
- `POSTGRES_PASSWORD`
- `GROWTHOS_ENCRYPTION_KEY` (32-byte base64 or strong passphrase; backend refuses `prod` startup if blank)
- `FRONTEND_ORIGIN` (HTTPS origin for CORS)
- Live Meta/WhatsApp credentials only after explicit business sign-off and app review.
