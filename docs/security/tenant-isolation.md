# GrowthOS — Multi-Tenant Isolation Design

**Document Status:** Baseline v1.0  
**Date:** 2026-12-27  

## 1. Isolation Strategy (Defense in Depth)

GrowthOS operates initially on shared PostgreSQL infrastructure with **five layers** of logical tenant isolation:

| Layer | Mechanism | Rule |
| :--- | :--- | :--- |
| **1. Authentication & Context** | `TenantContextFilter` + `TenantContextHolder` | Resolves `tenant_id` solely from verified OIDC JWT claim + membership check (or verified webhook `phone_number_id` lookup). Clears `ThreadLocal`/scoped value in `finally` to prevent pool bleed. |
| **2. Authorization (RBAC + Branch)** | Spring Security Method Security + Policy Checks | Rejects unassigned roles and enforces `branch_scope_json` for Branch Managers/Agents. Agency users switching tenants receive a newly validated scoped context — never raw client header trust. |
| **3. Application & Repository** | Tenant-aware base queries & mandatory `tenant_id` param | Every service/repository lookup filters by `(tenant_id, id)`. Returning `404` on foreign IDs prevents resource enumeration. |
| **4. Database Constraints & RLS** | `tenant_id NOT NULL` + composite FKs + PG RLS (S11) | Foreign keys include `tenant_id` so Tenant A cannot link to Tenant B records. Sprint 11 enables PostgreSQL Row-Level Security (`SET LOCAL app.current_tenant_id = ...`). |
| **5. Non-SQL Boundaries** | Namespaced Cache, Queues, Storage & Vector Memory | Valkey keys: `t:{tenantId}:...` · RabbitMQ messages carry immutable `tenant_id` header · Object storage keys: `tenants/{tenantId}/...` · `pgvector`: mandatory `WHERE tenant_id = :tenantId`. |

## 2. Explicit Anti-Patterns (Forbidden in Code Review)
- `repository.findById(id)` on business-owned entities without validating `tenant_id`.
- Reading `X-Tenant-Id` blindly without verifying the caller's membership against that tenant.
- Allowing an LLM/tool call to supply or override `tenant_id`.
- Caching tenant responses in TanStack Query without including `tenantId` in the query key (and clearing cache on tenant switch).
- Sharing mutable static maps across requests.

## 3. Mandatory Automated Isolation Test Matrix

Every new business module must add tests verifying that **Tenant A** cannot:
1. `GET` / `PATCH` / `DELETE` a Tenant B resource by exact UUID.
2. Link a Tenant A booking/lead/message to a Tenant B customer/service/branch ID.
3. Retrieve Tenant B documents via `MemoryService` (`pgvector` semantic search).
4. Receive Tenant B cached data from Valkey or stale React query cache after switching tenants.
5. View Tenant B analytics, audit logs, or pending approval requests.
