# ADR-0001: Modular Monolith First with Spring Modulith

- **Status:** Accepted
- **Date:** 2026-12-27

## Context
GrowthOS spans three engines (Business, Automation, Agentic AI) with ambitious enterprise goals. Starting with distributed microservices would introduce network latency, distributed transactions, heavy operational overhead, complex local setups, and higher cloud costs before product-market fit.

## Decision
Build the backend as a **single Spring Boot modular monolith** structured around 11 top-level domain modules under `services/backend/src/main/java/com/growthos/` (`identity`, `tenant`, `business`, `crm`, `messaging`, `booking`, `campaign`, `analytics`, `automation`, `agent`, `shared`), using **Spring Modulith** (Apache-2.0) to enforce strict package boundaries, verify zero cyclic dependencies in CI, and publish domain events reliably via a PostgreSQL transactional outbox (with optional RabbitMQ adapter when needed).

## Consequences
- **Positive:** Simple local setup, atomic ACID booking transactions, low hosting footprint, fast refactoring, enforced extraction seams for future microservices.
- **Negative:** All modules share JVM memory and DB pool initially; noisy-neighbor workloads require rate limits, bounded queues, and thread-pool isolation.
- **Revisit Trigger:** Extract messaging ingestion, AI execution workers, or analytics when measured CPU/memory/throughput limits justify independent scaling.
