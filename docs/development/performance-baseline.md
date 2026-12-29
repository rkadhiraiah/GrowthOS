# GrowthOS — Sprint 11 Performance Baseline

**Measured Date:** 2026-12-29 (UTC)
**Branch:** `feature/sprint-11-production-readiness`
**Environment:**
- **CPU / RAM / OS:** Intel Core i5-12500H · 16 GB RAM · Windows (WSL2 Docker Engine `29.10.2`)
- **Database:** Isolated `pgvector/pgvector:pg17` container (`--memory=512m`, ephemeral port `127.0.0.1:5439`, dev DB untouched)
- **Backend:** Repackaged Spring Boot 4.0.7 JAR (`-Xms128m -Xmx512m`, Java 25 runtime compiling `--release 21`, Spring profile `dev`)
- **Seeded Dataset:** 1 benchmark tenant, 1 branch (7-day hours), 1 service, 1 staff resource (7-day availability), **500 customers**, **500 leads**, **300 bookings** (`ANALYZE` executed prior to measurement), **9 Flyway migrations** (`V1`–`V9`)

---

## 1. 20-User Concurrent Load Benchmark (`20 concurrent × 5 waves = 100 requests/endpoint`)

Executed via Node.js `fetch` (`Promise.all` per wave, 3 warm-up requests per endpoint, `Cookie` session auth, `ApiRateLimitFilter` enabled at default `600 req/min/IP`):

| Endpoint | Target p95 | Measured p50 | Measured p95 | Measured max | Measured min | Status Codes | Error Rate |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| `GET /api/v1/health` | `< 100 ms` | `11.42 ms` | **`24.77 ms`** | `27.29 ms` | `5.02 ms` | `200 × 100` | **0.00%** |
| `GET /actuator/health/readiness` | `< 100 ms` | `9.97 ms` | **`15.93 ms`** | `18.90 ms` | `3.85 ms` | `200 × 100` | **0.00%** |
| `GET /api/v1/tenants/{t}/crm/customers?size=20` | `< 500 ms` | `52.67 ms` | **`106.44 ms`** | `134.11 ms` | `17.69 ms` | `200 × 100` | **0.00%** |
| `GET /api/v1/tenants/{t}/availability` | `< 750 ms` | `68.96 ms` | **`122.58 ms`** | `126.06 ms` | `30.94 ms` | `200 × 100` | **0.00%** |
| `GET /api/v1/tenants/{t}/analytics/overview` | `< 1500 ms` | `154.96 ms` | **`260.49 ms`** | `295.52 ms` | `68.69 ms` | `200 × 100` | **0.00%** |

All 500 benchmark requests completed with `200 OK` and comfortably met every initial MVP p95 target (between 3.8× and 6.3× faster than target).

---

## 2. Resource Footprint (Post-Benchmark Snapshot)

| Component | Configured Cap | Measured Usage | Notes |
| :--- | :---: | :---: | :--- |
| PostgreSQL 17 (`growthos-s11-pg`) | `512 MiB` | **`62.61 MiB` (12.23%)** | `docker stats --no-stream`; CPU `0.04%`, Net I/O `1.43MB / 1.61MB` |
| Backend JVM Process | `-Xmx512m` | **`432.07 MiB`** OS Working Set | `Get-Process.WorkingSet64`; `/actuator/metrics/**` requires auth (expected security behavior) |

---

## 3. PostgreSQL `EXPLAIN (ANALYZE, BUFFERS)` Findings

| Query | Plan Node | Index Used | Execution Time | Buffers (`shared hit`) | Assessment |
| :--- | :--- | :--- | :---: | :---: | :--- |
| `customers` list (`tenant_id`, `status='ACTIVE'`, `ORDER BY created_at DESC LIMIT 20`) | `Limit -> Index Scan` | `idx_customers_tenant_status_created` | **`0.037 ms`** | `2` | Optimal composite index scan; no sort needed. |
| `leads` grouped by `status` (500 rows, single tenant) | `HashAggregate -> Seq Scan` | *(none chosen — 11 pages)* | **`0.216 ms`** | `11` | Expected planner choice when 100% of table belongs to 1 tenant. `idx_leads_tenant_status_created` (`V3`) is present for multi-tenant selectivity. |
| `bookings` for resource & 4-day UTC range (`PENDING`/`CONFIRMED`) | `Bitmap Heap Scan -> Bitmap Index Scan` | `ex_bookings_no_overlap` (GiST) | **`0.439 ms`** | `10` | Uses GiST exclusion index effectively; removed 64 rows outside date window. If a single stylist accumulates thousands of historical active bookings, add a B-tree `(tenant_id, resource_id, start_at)` index only when `EXPLAIN` shows benefit. |
| `dispatch_jobs` claimable queue (`PENDING`/`RETRY_SCHEDULED`, `next_run_at <= NOW()`) | `Limit -> Sort -> Seq Scan` | *(empty table: 0 rows)* | **`0.062 ms`** | `3` | `idx_dj_claimable` (`V7`) exists for non-empty queues. |

*No schema migration (`V10`) was added because every query executed in under `0.5 ms` and required indexes already exist.*

---

## 4. Limitations & Pilot Re-Measurement Guidance
- Single-tenant dataset (500 customers / 500 leads / 300 bookings) over localhost loopback does not model multi-tenant TLS WAN latency, cold disk I/O, or `100k+`-row tables.
- Default HikariCP pool size is `5` (`DB_POOL_MAX`). Monitor `hikaricp.connections.pending` under real pilot load and raise only if database CPU/RAM permit.
- Re-run `EXPLAIN (ANALYZE, BUFFERS)` and load testing against staging data prior to scaling beyond pilot cohorts.
