# GrowthOS — Pilot Security & Compliance Review (`v1.0.0-rc.1`)

**Review Date:** 2026-12-30
**Scope:** Pre-pilot sign-off across Sprints 1–12 (`V1`–`V9`, `SecurityConfig`, `TrustedClientIpResolver`, `nginx.conf`, `docker-compose.staging.yml`, CI/CD, mock adapters)

## 1. Security Control Verification Matrix

| Area | Control | Status | Verification Evidence |
| :--- | :--- | :---: | :--- |
| **Auth & Sessions** | BCrypt(12), HTTP-only `SameSite=Lax` cookie, `changeSessionId()`, logout invalidation | **PASS** | `Sprint3AuthTenantIntegrationTest`, `sprint3-auth.spec.ts`, `sprint12-pilot-journey.spec.ts` |
| **CSRF & Headers** | SPA `X-XSRF-TOKEN`, CSP, `X-Frame-Options: DENY`, `nosniff`, `Referrer-Policy`, `Permissions-Policy` | **PASS** | `Sprint11SecurityHardeningIntegrationTest`, `nginx.conf` |
| **Tenant Isolation** | Composite `(tenant_id, id)` FKs + server-side `TenantContext` across all 8 business modules | **PASS** | `Sprint11SecurityHardeningIntegrationTest`, `cross-tenant-security.spec.ts` |
| **Proxy Spoofing (`SEC-S11-08`)** | Fail-closed `TrustedClientIpResolver` + Nginx header overwrite + pinned `172.28.0.10` + 0 exposed backend/PG ports | **PASS** | `TrustedClientIpResolverTest` (6/6), `Sprint11SecurityHardeningIntegrationTest`, live `nginx:1.27-alpine` echo test |
| **Secret Hygiene** | Externalized env vars, AES-256-GCM provider token encryption, Gitleaks CI | **PASS** | `gitleaks git main..HEAD`: `0 leaks` |
| **Spend & Messaging Guards** | `live-enabled=false` default, SHA-256 approval binding, consent & `STOP` suppression | **PASS** | `Sprint5`/`Sprint8`/`Sprint9` integration + E2E tests |
| **Audit Logging** | Immutable `audit_logs` + `agent_tool_calls`, structured JSON logs under `prod`/`staging` | **PASS** | `logback-spring.xml`, Sprint 3–11 integration tests |
| **Backups & Recovery** | SHA-256 manifest + isolated PG 17 restore verify (`initdb` race fixed) | **PASS** | `backup-db.ps1` + `restore-verify.ps1` (`flyway_applied=9`) |

## 2. Privacy, Retention & DPDP Act 2023 Readiness
- **Notice & Consent:** Pilot participants receive explicit mock-mode and data-processing notices prior to onboarding; customer marketing consent records include source, timestamp, and instant `STOP` opt-out suppression.
- **Data Retention:** Backup scripts retain 7 local dumps (encrypt off-host dumps with `age` or `gpg --symmetric --cipher-algo AES256` before uploading off-machine).
- **Access / Deletion Procedure (MVP Manual Runbook):** Until automated self-serve DPDP export/erasure endpoints ship post-MVP, Business Owners or Platform Admins fulfill erasure requests by archiving the customer record in CRM, withdrawing/suppressing messaging consents, and executing a reviewed tenant-scoped SQL anonymization procedure with audit logging.

## 3. Open Non-Blocking / Post-Pilot Items
- `SEC-S11-06` (`LOW`): `InMemoryRateLimiter` resets on restart; replace with Valkey/Redis before multi-replica scaling.
- `SEC-S11-07` (`LOW`): Enable PostgreSQL Row-Level Security (RLS) as defense-in-depth post-MVP.
- HTTPS certificate provisioning (`Caddy` / host Nginx + `SESSION_COOKIE_SECURE=true`) required before exposing any pilot instance outside `127.0.0.1`.
- Dependency CVE/container scanning (`Trivy` image scan) recommended inside CI prior to public internet GA.
