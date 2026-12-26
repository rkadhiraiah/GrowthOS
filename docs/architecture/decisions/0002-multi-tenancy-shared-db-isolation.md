# ADR-0002: Shared PostgreSQL with Strong Logical Tenant Isolation

- **Status:** Accepted
- **Date:** 2026-12-27

## Context
GrowthOS serves SMB clinics, salons, multi-branch brands, and marketing agencies. Provisioning a dedicated PostgreSQL instance or schema per SMB tenant increases migration complexity, backup overhead, and infrastructure cost per tenant.

## Decision
Start with a **shared PostgreSQL database** using strict logical isolation:
1. Every business-owned table carries `tenant_id UUID NOT NULL`.
2. Composite unique/foreign keys `(tenant_id, id)` prevent cross-tenant relational links.
3. Server-side `TenantContext` derives strictly from verified JWT claims or verified webhook channel mappings — never from untrusted client parameters.
4. Tenant-scoped `pgvector` queries enforce mandatory `tenant_id` filtering.
5. Add **PostgreSQL Row-Level Security (RLS)** as defense-in-depth during Sprint 11 hardening, while keeping datasource routing abstracted for future enterprise siloed tenants.

## Consequences
- **Positive:** Very low per-tenant infra cost, single Flyway migration stream, simple analytics across agency-permitted tenants.
- **Negative:** Higher discipline required — mitigated by automated cross-tenant isolation tests in CI and composite FKs.
