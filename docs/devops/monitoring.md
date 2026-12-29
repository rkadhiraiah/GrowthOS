# GrowthOS — Monitoring & Resource Usage Guide

**Document Status:** Approved Baseline v1.1  
**Date:** 2026-12-27  

---

## 1. Lightweight Local Monitoring (Default — 0 MB Extra RAM)

Use built-in OS/Docker commands and Spring Actuator instead of running Prometheus/Grafana continuously on a 16 GB laptop:

```powershell
# Live container RAM, CPU, and network usage
docker stats --no-stream

# Container disk usage (images, containers, volumes, build cache)
docker system df

# Windows free disk space check (keep >= 15 GB free!)
Get-PSDrive C

# Backend Actuator health & basic metrics (available once Sprint 2 scaffolds backend)
Invoke-RestMethod http://localhost:8080/actuator/health
Invoke-RestMethod http://localhost:8080/actuator/metrics/jvm.memory.used
```

## 2. Optional Full Observability Stack (Sprint 11 / On-Demand)

Enable only when tuning alerts or validating dashboards (adds ~512 MB RAM):
```powershell
docker compose -f infrastructure/docker/docker-compose.yml --profile observability up -d
```
- **Prometheus** (`http://localhost:9090`, Apache-2.0) — retention capped locally to `3d` / `256MB`.
- **Grafana OSS** (`http://localhost:3000`, AGPLv3 — **internal ops UI only**, never embedded in GrowthOS SaaS code).
- **OpenTelemetry** (Apache-2.0) — propagates `traceparent` across HTTP -> Outbox -> Worker -> AI ToolExecutor.

## 3. Core Metrics & Cardinality Rules
- HTTP p50/p95/p99 latency, 4xx/5xx error rate, JVM heap/GC.
- Domain counters: `bookings.confirmed.total`, `bookings.conflict.total`, `webhooks.received.total`, `webhooks.signature_failed.total`, `outbox.pending.count`, `dlq.depth`.
- AI counters: `ai.runs.total`, `ai.tokens.total`, `ai.policy_denied.total`, `ai.approval_pending.count`.
- **Never** attach unbounded `tenant_id`, `customer_id`, or phone numbers as Prometheus labels; keep per-tenant breakdowns inside SQL audit/usage tables.

## 4. Structured Log Hygiene (`NFR-008`)
- Under `prod` and `staging` profiles (`services/backend/src/main/resources/logback-spring.xml`), logs emit single-line JSON with `timestamp`, `level`, `service`, `correlationId`, `logger`, and `message`.
- Dev/test profiles keep human-readable text output with `%X{correlationId:-none}`.
- **Never** log phone numbers, message bodies, emails, JWT tokens, Meta secrets, or raw customer PII.
- `/actuator/health/liveness` and `/actuator/health/readiness` are public with `show-details: never`; `/actuator/metrics/**` requires authentication (`SecurityConfig`).
- Docker logs capped at `10m × 3 files` per container.
- Sprint 11 measured footprint: PG 17 `62.61 MiB / 512 MiB` (12.23%), backend JVM OS working set `432.07 MiB` (`-Xmx512m`). See [performance-baseline.md](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/development/performance-baseline.md).
