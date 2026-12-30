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

## 2. Not Yet Executed (Deferred Post-Pilot)
- Live disk-full (`ENOSPC`) container fault injection.
- Live `SIGKILL` of a mid-flight broadcast worker after external HTTP accept (`EC-020`).
- Real Meta Cloud API `429`/`5xx` timeout fault injection (requires live sandbox credentials).
