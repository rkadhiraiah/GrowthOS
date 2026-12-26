# ADR-0003: Core Technology Stack, Compatibility & License Verification

- **Status:** Accepted
- **Date:** 2026-12-27

## Context
We need an open-source-first, commercially safe, low-cost, actively maintained stack with strong AI, multi-tenancy, and testing ecosystems.

## Decision
Adopt the following baseline stack (verified Dec 2026):
- **Backend:** Java 21 LTS (upgrade path to Java 25 LTS), Spring Boot 4.2.x, Spring Framework 7, Spring Security, Spring Data JPA, Spring Modulith 2.2.x, Spring AI 2.0.x, Maven (all Apache-2.0 / GPLv2+CE).
- **Data & Messaging:** PostgreSQL 18.x/19.x + `pgvector` (PostgreSQL License), Flyway Community (Apache-2.0), RabbitMQ 4.4.x (MPL-2.0), **Valkey 9.2.x** (BSD-3-Clause, chosen over Redis RSAL/SSPL).
- **IAM:** Keycloak 26.8.x (Apache-2.0) for staging/prod OIDC/OAuth2; dev profile strictly excluded from `prod`.
- **Frontend:** React 19.3.x, TypeScript, Vite 8.x, Tailwind CSS 4.x, shadcn/ui, TanStack Query 5.x (all MIT).
- **Testing:** JUnit, Mockito, Testcontainers Java 2.x, Playwright 1.66.x (EPL/MIT/Apache-2.0).
- **Observability:** OpenTelemetry (Apache-2.0), Prometheus 3.x (Apache-2.0), Grafana OSS 13.x (AGPLv3 — operated unmodified internally only, never embedded/redistributed inside SaaS product code).
- **CI/CD:** Woodpecker CI 3.20.x (Apache-2.0) preferred for lightweight container-native builds; Jenkins LTS (MIT) supported as alternative.

## Consequences
- **Positive:** Zero paid software licenses required; no SSPL/RSAL traps; aligned Spring Boot 4 + Spring AI 2 + Spring Modulith 2 baseline.
- **Negative:** Pin exact BOM versions and run OWASP/Trivy vulnerability checks in CI; monitor Java 25 annotation processor compatibility before upgrading from Java 21.
