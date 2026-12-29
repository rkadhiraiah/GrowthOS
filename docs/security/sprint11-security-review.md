# GrowthOS Sprint 11 Security Review (OWASP ASVS 5.0 & API Top 10)

## Scope & Methodology
Reviewed all 12 Spring Modulith modules (`identity`, `tenant`, `business`, `crm`, `messaging`, `booking`, `campaign`, `automation`, `ads`, `agent`, `analytics`, `shared`), Flyway `V1`–`V9`, `SecurityConfig`, `application*.yml`, `docker-compose*.yml`, and `.github/workflows/ci.yml` against OWASP ASVS 5.0 (target L2 baseline) and OWASP API Security Top 10 (2023). *Note: This review strengthens baseline controls without claiming formal ASVS certification.*

## Risk-Ranked Findings

| ID | Severity | Finding | Status | Mitigation |
| :--- | :---: | :--- | :---: | :--- |
| `SEC-S11-01` | **HIGH** | Missing rate limiting on `/api/v1/auth/login`, `/api/v1/auth/register`, and general API routes | **Fixed** | Added `RateLimiter` interface, `InMemoryRateLimiter` (single-instance MVP; documented seam for Valkey/Redis), and `ApiRateLimitFilter` (`429` + `Retry-After` + `growthos.security.rate_limited` counter). |
| `SEC-S11-02` | **HIGH** | `/v3/api-docs` remained enabled in `application-prod.yml` (only `swagger-ui` was disabled) | **Fixed** | Set `springdoc.api-docs.enabled: false`, `server.max-http-request-header-size: 16KB`, `server.error.include-message: never`, `include-stacktrace: never`, and 5 MB multipart limits. |
| `SEC-S11-03` | **MEDIUM** | Missing `Content-Security-Policy` and `Permissions-Policy` HTTP headers | **Fixed** | Added CSP (`default-src 'self'; frame-ancestors 'none'; object-src 'none'; base-uri 'self'`) and `Permissions-Policy` in `SecurityConfig` and `nginx.conf`. |
| `SEC-S11-04` | **MEDIUM** | Plain-text console logs in `prod`/`staging` instead of structured JSON | **Fixed** | Added `logback-spring.xml` outputting JSON with `timestamp`, `level`, `service`, `correlationId`, `logger`, `message` under `prod,staging`. |
| `SEC-S11-05` | **MEDIUM** | CI used `npm install` instead of `npm ci` and lacked artifact upload / staging Compose validation | **Fixed** | Updated `.github/workflows/ci.yml` with job-level least-privilege `permissions`, `npm ci`, `npm audit`, staging Compose check, and artifact uploads. |
| `SEC-S11-06` | **LOW** | Single-instance `InMemoryRateLimiter` resets on restart and does not coordinate across replicas | **Accepted (MVP)** | Documented clearly in `InMemoryRateLimiter`; swap in Valkey/Redis implementation before multi-replica scaling. |
| `SEC-S11-07` | **LOW** | PostgreSQL Row-Level Security (RLS) defense-in-depth not yet enabled (app-layer + composite FK isolation active) | **Planned (Post-MVP)** | Verified 8-module cross-tenant isolation via `Sprint11SecurityHardeningIntegrationTest`. |
| `SEC-S11-08` | **MEDIUM** | `ApiRateLimitFilter.resolveClientIp()` trusted the first `X-Forwarded-For` value; `nginx.conf` used `$proxy_add_x_forwarded_for` (which appends instead of overwriting) | **Fixed** | Added `TrustedClientIpResolver` (fail-closed to `request.getRemoteAddr()`, explicit IP/CIDR allowlist, no automatic private-network trust, strict single-header numeric IPv4/IPv6 canonicalization, ignores `X-Real-IP`/`Forwarded`). Updated `infrastructure/docker/nginx.conf` (`X-Forwarded-For $remote_addr`, `X-Real-IP $remote_addr`, `Forwarded ""`) and `docker-compose.staging.yml` (pinned `web` at `172.28.0.10`, `GROWTHOS_TRUSTED_PROXIES=172.28.0.10`, zero exposed ports on `backend`/`postgres`). Verified via `TrustedClientIpResolverTest` (6/6), `Sprint11SecurityHardeningIntegrationTest`, `nginx -t`, and live `nginx:1.27-alpine` header-overwrite echo test. |
| `SEC-S11-09` | **MEDIUM** | `restore-verify.ps1` had a PG Docker `initdb` Unix-socket readiness race and did not fail on non-zero `pg_restore` / empty row counts | **Fixed** | Updated `restore-verify.ps1` (TCP readiness + double `SELECT 1` + strict exit-code & integer count validation) and `backup-db.ps1` (strict exit-code checks). |

## Verified Controls
- BCrypt(12) password hashing, HTTP-only `SameSite=Lax` cookies, `changeSessionId()` session fixation protection, SPA CSRF (`X-XSRF-TOKEN`), raw-body HMAC-SHA256 Meta webhook verification.
- Cross-tenant reads rejected (`403`/`404`) across all 8 business modules (`CRM`, `Messaging`, `Booking`, `Broadcasts`, `Ads`, `Agentic AI`, `Analytics/Dashboards/Exports`, `Automation`).
- Live WhatsApp broadcasts (`growthos.broadcast.live-enabled=false`) and live Meta ad spend (`growthos.ads.live-enabled=false`) disabled by default.
- Zero secrets in Git history (verified by Gitleaks).
