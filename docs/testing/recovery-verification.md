# GrowthOS `v1.0.0-rc.1` — Recovery Verification Report

**Executed Date:** 2026-12-30
**Target:** Isolated ephemeral PostgreSQL 17 containers (`growthos-ec-pg` -> `growthos-ec-restore-pg`; dev DB `growthos-postgres` untouched)

## 1. Populated Multi-Tenant Backup & Restore Drill (`EC-036`)
Executed directly on the database populated by **all 11 Playwright E2E specs**:

| Metric | Pre-Backup (`growthos-ec-pg`) | Post-Restore (`growthos-ec-restore-pg`) | Match? |
| :--- | :---: | :---: | :---: |
| `tenants` | `14` | `14` | **YES** |
| `users` | `12` | `12` | **YES** |
| `customers` | `10` | `10` | **YES** |
| `leads` | `6` | `6` | **YES** |
| `bookings` | `3` | `3` | **YES** |
| `audit_logs` | `173` | `173` | **YES** |
| `flyway_schema_history` (`success = TRUE`) | `9` | `9` | **YES** |

- **Dump format & size:** `pg_dump -Fc`, **`268,888 bytes`** (`262.6 KiB`).
- **SHA-256 verified:** `ae8502a58a5c920580162b03fe4aadc818d74c7407e143e3d4bc78793fbb726f`.
- **Negative integrity test:** Tampered `.sha256` manifest (`0000...`) rejected loudly (`TAMPER_CHECK_BLOCKED_OK: SHA-256 mismatch!`).
- **Measured restore RTO:** **`7,915 ms` (~7.9 seconds)** including container startup, TCP readiness wait, `pg_restore`, and parity check.

## 2. Database Outage Recovery (`EC-034`)
- Paused `growthos-ec-pg` while backend stayed alive -> `/actuator/health/readiness` returned **`503 Service Unavailable`** (after `DEF-EC-04` fix adding `group.readiness.include: readinessState,db`).
- Unpaused `growthos-ec-pg` -> `/actuator/health/readiness` recovered automatically to **`200 UP`**; `/actuator/health/liveness` returned **`200 UP`**.

## 3. Broadcast Crash, Ambiguous Timeout & JVM Restart Recovery (`EC-015`, `EC-020`, `EC-035`)
- **`EC-015` (Ambiguous timeout):** `MockWhatsAppAdapter` `[SIMULATE_AMBIGUOUS_TIMEOUT]` transitioned both `dispatch_jobs` and `broadcast_recipients` to `PENDING_RECONCILIATION` with `message_id` preserved; `DefaultBroadcastMessagingPort` preserves `AMBIGUOUS_OUTCOME` on repeat lookups; second `dispatch-now` claimed `0` jobs and sent `0` duplicates.
- **`EC-020` (Worker crash / stale lease):** `DispatchJobService.recoverStaleProcessingJobs()` moved a `PROCESSING` job older than 5 minutes into `PENDING_RECONCILIATION` (never re-queuing back to `PENDING`), recording a `WORKER_LOST` attempt and `BROADCAST_STALE_JOB_RECOVERED` audit entry while keeping the campaign `RUNNING`.
- **`EC-035` (Application restart):** Healthy `PENDING` jobs dispatched once while opted-out recipients were suppressed (`SKIPPED_CONSENT_WITHDRAWN`). Live backend JVM force-stop and restart against the same PG 17 database preserved all state (`pre_tenants=14 post_tenants=14`) and restored `/actuator/health/readiness` to `200 UP`.

## 4. Application Cleanup
- All ephemeral containers (`growthos-ec-pg`, `growthos-ec-restore-pg`), temporary dumps, and Vite/backend processes terminated cleanly.
- Normal dev DB (`growthos-postgres` on `5432`) remained healthy and untouched.
