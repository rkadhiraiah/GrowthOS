# GrowthOS `v1.0.0-rc.1` — Concurrency & Race-Condition Report

**Executed Date:** 2026-12-30
**Database Engine:** Real PostgreSQL 17 (`pgvector/pgvector:pg17` via Testcontainers)

## 1. Verified Concurrent Scenarios

| Scenario | Mechanism Enforced | Observed Result | DB Invariant Verified |
| :--- | :--- | :--- | :--- |
| **Duplicate CRM customer creation (`EC-007`)** | Partial unique index `uq_customers_tenant_phone_active` (`SQLState 23505`) | **`1 × 201 Created`, `1 × 409 Conflict`** | Exactly **1** active row in `customers` |
| **Double booking same slot (`EC-016`)** | GiST exclusion constraint `ex_bookings_no_overlap` (`SQLState 23P01`) | **`1 × 201 Created`, `1 × 409 Conflict`** | Zero overlapping active bookings |
| **Booking creation vs. reschedule race (`EC-017`)** | GiST exclusion constraint `ex_bookings_no_overlap` (`SQLState 23P01`) | **`1 × 200/201`, `1 × 409 Conflict`** | Zero overlapping active bookings |
| **Concurrent broadcast job claiming (`S8`)** | PostgreSQL `FOR UPDATE SKIP LOCKED` | Disjoint job batches claimed | Zero duplicate dispatch jobs |
| **Simultaneous Agent approval execution (`EC-028`)** | **`@Lock(PESSIMISTIC_WRITE)` (`FOR UPDATE`)** *(added in `DEF-EC-01`)* | **`1 × 200 OK`, `1 × 409 Conflict`** | Exactly **1** booking created |
| **Broadcast & Ad approval concurrent decide (`DEF-EC-02`)** | **`@Lock(PESSIMISTIC_WRITE)` (`FOR UPDATE`)** | Row-serialized transition | At-most-once approval decision |
| **Concurrent dashboard update (`EC-033`)** | Optimistic `expectedVersion` check | **`1 × 200 OK`, `1 × 409 Conflict`** | Stale write rejected cleanly |

## 2. Defects Found & Fixed
- **`DEF-EC-01` (P0):** `AgentApprovalRepository.findByTenantIdAndId` lacked pessimistic write locking; two concurrent `APPROVE` requests could race past `executedOnce == false`. Fixed with `findByTenantIdAndIdForUpdate`.
- **`DEF-EC-02` (P0):** `BroadcastApprovalRepository` and `AdApprovalRepository` lacked row locks during `decide()`. Fixed with `findByTenantIdAndIdForUpdate` in both repositories and services.

## 3. Not Yet Tested Under Concurrency Chaos
- Full multi-replica JVM race across two separate Spring Boot containers (planned alongside Valkey/Redis rate limiter post-MVP).
- Live network-partitioned `SIGKILL` mid-outbound HTTP call (`EC-015`/`EC-020`).
