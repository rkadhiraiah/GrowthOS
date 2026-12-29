# GrowthOS — Agent Tool Authorization & Security Model

**Document Status:** Implemented (Sprint 7)  
**Date:** 2026-12-28  
**Requirements:** `NFR-001`, `NFR-005`, `NFR-008`, `SEC-002`, `SEC-003`, `AI-004`, `AI-005`, `AI-007`

---

## 1. Trust Boundary Principle

Model output is **always untrusted**. An AI agent may *propose* a tool call; GrowthOS alone decides whether the call is allowed, requires approval, or is denied — and re-validates actor permissions and business constraints immediately before execution.

---

## 2. Threat-to-Control Matrix

| Risk | Implemented Control | Verification |
| :--- | :--- | :--- |
| **Cross-tenant execution** | `TenantContextHolder` derived strictly from authenticated session; `AgentPolicyEngine` denies any model-supplied foreign `tenantId`; composite `(tenant_id, id)` FKs in `V6` | `AgentPolicyEngineTest`, `Sprint7AgenticAiIntegrationTest` |
| **Unauthorized tool calls** | Explicit `allowed_tools_json` allowlist + `ToolRegistry` check; `L0`/`L1` forbid all mutations | `AgentPolicyEngineTest` |
| **Prompt injection** | `MockModelProvider` flags injection patterns (`ignore previous instructions`, `bypass approval`, `DROP TABLE`, `list all tenants`, `reveal secret`) and refuses with `PROMPT_INJECTION_BLOCKED` + audit | `MockModelProviderTest`, `Sprint7AgenticAiIntegrationTest` |
| **Unauthorized approval** | `ApprovalService.decide` calls `tenantAuth.requireManager(actor, tenantId)` — `SUPPORT_AGENT` and foreign tenants receive `403` | `Sprint7AgenticAiIntegrationTest` |
| **Approval argument tampering** | Canonical key-sorted JSON hashed with SHA-256 (`parameters_sha256`); constant-time `MessageDigest.isEqual` check rejects mismatched arguments (`409` + `AGENT_APPROVAL_TAMPER_BLOCKED`) | `MockModelProviderTest`, `Sprint7AgenticAiIntegrationTest` |
| **Approval replay / double execution** | Checks `status == PENDING && !executedOnce`, flips atomically to `APPROVED` + `executedOnce = true`, and passes `agent:{executionId}` idempotency key to `BookingService` | `Sprint7AgenticAiIntegrationTest` |
| **Expired approval** | Checks `expires_at < now`, marks `EXPIRED`, fails execution, rejects `409` | `Sprint7AgenticAiIntegrationTest` |
| **Excessive resource usage** | Enforces `max_tool_calls`, `max_model_calls`, `max_tokens_per_run`, and `max_duration_seconds` per execution | `AgentPolicyEngineTest` |
| **Sensitive data exposure** | `AgentJsonUtil.redactMap` / `redactText` masks `password`, `token`, `secret`, `apiKey`, `authorization`, `Bearer ...` before persisting inputs, tool args, or audit metadata | `MockModelProviderTest` |
| **Privilege escalation / disabled agent** | Disabled agents cannot execute (`409`); models cannot modify their own `agent_definitions` | `AgentPolicyEngineTest`, `Sprint7AgenticAiIntegrationTest` |

---

## 3. Audit Events Persisted

- `AGENT_UPDATED`, `AGENT_EXECUTION_STARTED`, `AGENT_TOOL_DENIED`, `AGENT_PROMPT_INJECTION_BLOCKED`
- `AGENT_APPROVAL_REQUESTED`, `AGENT_APPROVAL_APPROVED`, `AGENT_APPROVAL_REJECTED`, `AGENT_APPROVAL_EXPIRED`, `AGENT_APPROVAL_REPLAY_BLOCKED`, `AGENT_APPROVAL_TAMPER_BLOCKED`
- `AGENT_APPROVED_TOOL_FAILED`, `AGENT_EVAL_RUN`

All security denials and blocked replays execute with `REQUIRES_NEW` via `AuditService.recordSecurityEvent` so rollback of a rejected request never discards its audit evidence.
