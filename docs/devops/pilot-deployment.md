# GrowthOS — Pilot Deployment Guide (`v1.0.0-rc.1`)

## 1. Zero-Cost / Low-Cost Hosting Options & Honest Limits
| Option | Estimated Software/Infra Cost | Suitability & Limits |
| :--- | :---: | :--- |
| **Local / Staging Docker Compose** (`docker-compose.staging.yml`) | **₹0** | Best for controlled mock-mode validation (`~1.15 GB RAM` total caps). Not internet-accessible without a tunnel/VPS. |
| **Oracle Cloud Always Free ARM / Modest VPS** | **₹0–₹600/mo** | Suitable for 5 pilot businesses with Caddy/Nginx TLS + off-host encrypted backups. Watch free-tier reclaim policies & disk limits. |

*External API cost separation:* Meta WhatsApp Cloud fees, Meta Ads spend, and cloud LLM API fees are **not free** and remain disabled (`live-enabled=false`) during Phase 1 pilot.

## 2. Production-Like Stack Architecture (`infrastructure/docker/docker-compose.staging.yml`)
- **`postgres`** (`pgvector/pgvector:pg17`): `512m` RAM cap, `1.0` CPU, persistent volume `staging_pg_data`, **0 published host ports**.
- **`backend`** (`infrastructure/docker/Dockerfile.backend`, non-root Temurin 21 JRE Alpine): `-Xms128m -Xmx512m`, `512m` RAM cap, `1.0` CPU, `stop_grace_period: 20s`, **0 published host ports**, `GROWTHOS_TRUSTED_PROXIES=172.28.0.10`.
- **`web`** (`nginx:1.27-alpine`): `128m` RAM cap, `0.5` CPU, pinned `172.28.0.10` on `staging_net` (`172.28.0.0/24`), binds `127.0.0.1:${STAGING_PORT:-8088}:80`, overwrites `X-Forwarded-For` / `X-Real-IP` and clears `Forwarded`.
- **Log rotation:** `json-file` driver capped at `10m × 3` files per container.

## 3. Deployment Steps
```powershell
# 1. Build artifacts
mvn -f services/backend/pom.xml -B clean package
npm --prefix apps/web run build

# 2. Build immutable release-candidate backend image
docker build -t growthos-backend:1.0.0-rc.1 -f infrastructure/docker/Dockerfile.backend .

# 3. Provide externalized secrets (never commit .env.staging!)
# Required: POSTGRES_PASSWORD, GROWTHOS_ENCRYPTION_KEY, FRONTEND_ORIGIN
# For mock-mode pilot explicitly set:
#   GROWTHOS_WHATSAPP_ADAPTER=mock, GROWTHOS_META_ADS_ADAPTER=mock, GROWTHOS_SOCIAL_ADAPTER=mock
# Keep: GROWTHOS_BROADCAST_LIVE_ENABLED=false, GROWTHOS_ADS_LIVE_ENABLED=false
$env:GROWTHOS_BACKEND_IMAGE = "growthos-backend:1.0.0-rc.1"
docker compose -f infrastructure/docker/docker-compose.staging.yml --env-file infrastructure/docker/.env.staging up -d

# 4. Smoke checks
Invoke-RestMethod http://127.0.0.1:8088/api/v1/health
Invoke-RestMethod http://127.0.0.1:8088/api/v1/auth/csrf
```

## 4. Measured Smoke Deployment Results (`2026-12-29 UTC`, `growthos-backend:1.0.0-rc.1`)
- **Backend OCI image:** `575,259,535 bytes` (`548.6 MiB`, Eclipse Temurin 21 JRE Alpine, non-root `growthos`).
- **3-container health & port isolation:**
  - `growthos-staging-backend-1`: healthy, `8080/tcp` internal only, **`325.2 MiB / 512 MiB` (63.51%)**, CPU `0.20%`.
  - `growthos-staging-postgres-1`: healthy, `5432/tcp` internal only, **`55.59 MiB / 512 MiB` (10.86%)**, CPU `0.02%`.
  - `growthos-staging-web-1` (Nginx `1.27-alpine`): `127.0.0.1:8088->80/tcp`, **`14.16 MiB / 128 MiB` (11.06%)**, CPU `0.00%`.
  - **Combined pilot stack RAM:** **`394.95 MiB`** (~3.4% of a 16 GB machine).
- **Smoke responses:** `GET /` `200`, `GET /api/v1/health` `200` (`X-Correlation-Id` + `Content-Security-Policy` set), `GET /api/v1/auth/csrf` `200`, backend JSON logs confirmed (`timestamp`, `level`, `service`, `correlationId`, `logger`, `message`).
- **Backup & restore on live staging PG:** `233,094 bytes`, SHA-256 `5052df89ee08301e7fd9642bc88207fab4ac969c886be1345e90fb66eda59e34`, `RESTORE_VERIFY_OK: flyway_applied=9 tenants=0 elapsed_ms=8447`.
- **Minor observations noted:**
  - Proxied `/api/` responses carried duplicate `X-Frame-Options: DENY, DENY` (both Spring Security and Nginx emit it — harmless, polish later).
  - `/v3/api-docs` is disabled in `application-prod.yml` and not proxied by Nginx; Nginx SPA fallback returns `index.html` for non-`/api/` paths.
  - Under `SPRING_PROFILES_ACTIVE=prod`, explicitly pass `GROWTHOS_WHATSAPP_ADAPTER=mock`, `GROWTHOS_META_ADS_ADAPTER=mock`, and `GROWTHOS_SOCIAL_ADAPTER=mock` in `.env.staging` so `/api/v1/health` reports mock adapter names clearly (default `live-enabled=false` remained active regardless).

## 5. HTTPS & Reverse Proxy (`docker-compose.pilot-https.yml` + `nginx.https.conf`)
For external pilot access, use `infrastructure/docker/docker-compose.pilot-https.yml` with externally mounted TLS certificates (`PILOT_CERTS_DIR`, never committed to Git) and `SPRING_PROFILES_ACTIVE=staging` for mock-mode pilots (`ProfileSafetyGuard` intentionally blocks mock adapters under `prod`).
- **Verified locally with ephemeral self-signed cert (`2026-12-30`):**
  - HTTP `http://127.0.0.1:18080/api/v1/health` → **`301` redirect to `https://...`**
  - HTTPS `GET /` → **`200`**, `GET /api/v1/health` → **`200 UP`** (`activeProfiles: ["staging"]`, all 4 adapters `mock`)
  - Headers verified: **`Strict-Transport-Security: max-age=31536000; includeSubDomains`**, `Content-Security-Policy` set, **single `X-Frame-Options: DENY`** (duplicate removed)
  - Login cookie verified: **`GROWTHOS_SESSION=...; Path=/; Secure; HttpOnly; SameSite=Lax`**
  - Port isolation: **`backend` (`8080/tcp`) and `postgres` (`5432/tcp`) have `0` published host ports**.
- If an extra CDN/load balancer sits ahead of `nginx.https.conf`, configure explicit `set_real_ip_from` / `real_ip_header` rules.
