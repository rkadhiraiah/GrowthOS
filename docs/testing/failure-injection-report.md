# GrowthOS `v1.0.0-rc.1` — Failure-Injection Report

**Executed Date:** 2026-12-30
**Scope:** Non-destructive fault injection against isolated ephemeral PostgreSQL 17 (`127.0.0.1:5439`). Normal dev DB (`growthos-postgres` on `5432`) was never touched.

## 1. Faults Injected & Verified

| Fault | Method | Expected Behavior | Actual Observed Result | Status |
| :--- | :--- | :--- | :--- | :---: |
| **PostgreSQL freeze / outage (`EC-034`)** | `docker pause growthos-ec-pg` while backend live | `/actuator/health/readiness` degrades to `503 DOWN` | **Before fix:** falsely returned `200 UP` (`DEF-EC-04`!). **After fix (`readinessState,db`):** returned **`503`**, recovered to **`200 UP`** after `docker unpause` | **PASS (Fixed)** |
| **DB transaction rollback (`EC-034`)** | Failing booking outside operating hours | Zero partial rows persisted | `bookings` count unchanged before/after `409` | **PASS** |
| **Tampered backup checksum (`EC-036`)** | Overwrote `.sha256` with `0000...` | `restore-verify.ps1` must abort loudly | **`TAMPER_CHECK_BLOCKED_OK: SHA-256 mismatch!`** (non-zero throw) | **PASS** |
| **Malformed JSON / bad UUID (`EC-038`)** | Sent truncated JSON & invalid UUID path | Controlled `400` Problem JSON, no stack trace | **After fix (`DEF-EC-03`):** `400` Problem JSON, zero `java.lang` / stack traces | **PASS (Fixed)** |
| **Prompt injection (`EC-030`)** | Malicious instruction inside booking request | Refused before any mutation | `PROMPT_INJECTION_BLOCKED`, audited | **PASS** |
| **Out-of-order WA delivery receipts (`EC-012`)** | `READ -> DELIVERED -> SENT -> FAILED` via HMAC webhook | Status never regresses | Persisted message stayed **`READ`** | **PASS** |
| **Live Meta disabled guard (`S8`/`S9`)** | Dispatch/activate against disabled live flag | Fail closed / dead-letter; zero real spend | `live-enabled=false` enforced; zero external API calls | **PASS** |
| **Ambiguous provider timeout (`EC-015`)** | `[SIMULATE_AMBIGUOUS_TIMEOUT]` in `MockWhatsAppAdapter` | No blind retry; `PENDING_RECONCILIATION` + `messageId` link | `claimed=1, sent=0, retried=0, pendingReconciliation=1`; 2nd run `claimed=0`; 1 `messages` row | **PASS** |
| **Crashed worker stale lease (`EC-020`)** | Job stuck in `PROCESSING` (`locked_at = NOW() - 10m`) | Move to `PENDING_RECONCILIATION` (never re-queue to `PENDING`) | `WORKER_LOST` attempt + `BROADCAST_STALE_JOB_RECOVERED` audit; healthy `PENDING` sent once | **PASS** |
| **Backend JVM kill & restart (`EC-035`)** | `Stop-Process -Force` + fresh JVM start on same PG 17 | Readiness recovers; persisted records intact | `APP_RESTART_RECOVERY_OK: pre_tenants=14 post_tenants=14` | **PASS** |
| **Mock adapter under `prod` profile** | Boot `docker-compose.pilot-https.yml` with `prod` + mock adapters | Fail fast on startup | `ProfileSafetyGuard` threw `IllegalStateException` and refused boot | **PASS** |

## 2. Container Vulnerability Scan & Remediation (`Trivy`, 2026-12-30)
- **Before patch (`growthos-backend:1.0.0-rc.1-hardened`, Spring Boot `4.0.7`):**
  - `alpine 3.24.4`: **`19 HIGH, 0 CRITICAL`** (`busybox`, `busybox-binsh`, `ssl_client`, `openssl`, `libcrypto3`, `libssl3`, `sqlite-libs`).
  - `app/app.jar`: **`24 total (10 CRITICAL, 14 HIGH)`** (`spring-boot-security`, `spring-webmvc`, `spring-web`, `spring-beans`, `tomcat-embed-core`, `postgresql`, `jackson-core`, `jackson-databind`).
- **Patch applied:** Bumped `spring-boot-starter-parent` `4.0.7` → **`4.0.11`** + added `apk update && apk upgrade --no-cache` to `infrastructure/docker/Dockerfile.backend`.
- **After patch (`growthos-backend:1.0.0-rc.1-patched`, `--severity HIGH,CRITICAL --ignore-unfixed --exit-code 1`):**
  - `alpine 3.24.4`: **`0`**
  - `app/app.jar`: **`0`**
  - Exit code: **`0` (`TRIVY_EXIT=0`)**.

## 3. Not Yet Executed (Deferred Post-Pilot)
- Live disk-full (`ENOSPC`) container fault injection.
- Real Meta Cloud API `429`/`5xx` timeout fault injection (requires live sandbox credentials).
