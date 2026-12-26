# GrowthOS — Agentic AI Architecture

**Document Status:** Baseline v1.0  
**Date:** 2026-12-27  
**Framework:** Spring AI 2.0.x + MCP-compatible tool interfaces + PostgreSQL `pgvector` + optional Ollama  

---

## 1. Design Philosophy

AI in GrowthOS is **controlled, model-independent, tenant-isolated, observable, and optional**:
- Business operations (CRM, bookings, WhatsApp inbox, opt-out handling) **never depend on an LLM**.
- Agents act strictly as constrained principals (`AI_AGENT`) invoking authorized Business Engine service ports via typed tools — **never** touching PostgreSQL, Valkey, S3, or shell infrastructure directly.
- Every sensitive action pauses behind an explicit human approval workflow.

## 2. Core Component Architecture

```mermaid
flowchart LR
    IN["Trigger (Inbound Msg / User UI / Automation Event)"] --> GW["AgentGateway"]
    GW --> REG["AgentRegistry"]
    GW --> ORC["AgentOrchestrator"]
    ORC --> MEM["MemoryService (tenant_id + pgvector)"]
    ORC --> MP["ModelProvider (Spring AI / Ollama / Mock)"]
    ORC --> TREG["ToolRegistry (MCP-compatible schemas)"]
    ORC --> POL["PolicyEngine"]
    POL -->|"ALLOW"| TEX["ToolExecutor -> Business Service Port"]
    POL -->|"REQUIRE_APPROVAL"| APR["ApprovalService (Queue)"]
    POL -->|"DENY"| AUD["AgentAuditService"]
    APR -->|"Human Approved"| TEX
    TEX --> AUD
    ORC --> REP["AgentExecutionRepository + UsageLedger"]
```

| Component | Responsibility |
| :--- | :--- |
| `AgentGateway` | Validates tenant context, quota limits, rate limits, and routes requests to authorized agents. |
| `AgentRegistry` | Stores versioned agent definitions, system prompts, autonomy tier, model target, budgets, and tool allowlists. |
| `AgentOrchestrator` | Runs bounded reasoning/tool loops enforcing timeouts, retry caps, `max_tokens_per_run`, and `max_tool_calls`. |
| `ModelProvider` | Provider-agnostic abstraction backed by Spring AI (OpenAI/Anthropic/Gemini compatible APIs), optional self-hosted **Ollama**, and a deterministic **MockProvider** for CI/offline dev. |
| `ToolRegistry` | MCP-compatible catalog declaring tool name, JSON input/output schema, required RBAC role, and risk tier (`READ`, `DRAFT`, `SENSITIVE_MUTATION`). |
| `ToolExecutor` | Validates schema, binds authenticated `tenant_id` (ignoring any model-supplied `tenant_id`), invokes Business Engine public service port, validates output. |
| `PolicyEngine` | Evaluates autonomy tier, allowlists, consent flags, spending rules, and prompt-injection guardrails before every tool invocation. |
| `ApprovalService` | Persists `PENDING` `ApprovalRequest` items with expiry and required approver role; executes only once verified human approval is recorded. |
| `MemoryService` | Tenant-isolated short-term thread context + long-term RAG via PostgreSQL `pgvector` with mandatory `tenant_id` filter predicate. |
| `AgentExecutionRepository` | Stores run metadata, latency, token counts, and estimated inference costs linked to `usage_ledger`. |
| `AgentAuditService` | Immutable append-only trace of prompts (hashed/masked), tool calls, policy decisions, handoffs, and approvals. |

## 3. Agent Autonomy Levels

| Level | Label | Permitted Behavior | Human Approval |
| :---: | :--- | :--- | :--- |
| **L0** | Read & Explain | Read authorized tenant data, summarize threads, explain KPIs. | Not required for `READ` tools. |
| **L1** | Recommend | Draft replies, suggest slots, propose campaign ideas/segments. | Human must send/apply manually. |
| **L2** | Prepare for Approval | Populate draft bookings, discount proposals, broadcast drafts, or ad drafts. | **Mandatory** approval queue before mutation/send. |
| **L3** | Authorized Execution | Execute explicitly whitelisted low-risk operations (e.g., confirm slot within policy) configured per tenant. | Pre-authorized policy + full audit + instant pause/kill-switch. |
| **L4** | Multi-Step Coordination | Coordinate approved multi-step workflows across tools/sub-agents *(Post-MVP only)*. | Requires prior evaluation certification & human gate on sensitive steps. |

## 4. Planned Agent Catalog

| # | Agent | MVP Phase | Default Autonomy | Core Allowed Tools |
| :---: | :--- | :---: | :---: | :--- |
| 1 | **Customer Support Agent** | MVP (S9–S10) | `L0–L1` | `knowledge.search`, `services.list`, `conversation.draftReply`, `conversation.handoff` |
| 2 | **Booking Agent** | MVP (S9–S10) | `L1–L2` | `services.list`, `availability.getSlots`, `booking.prepareDraft`, `booking.confirm` *(L3 opt-in later)* |
| 3 | **Analytics Agent** | MVP (S10) | `L0` | `analytics.getFunnel`, `analytics.getBookingSummary`, `analytics.getCostBreakdown` |
| 4 | **Sales Agent** | Post-MVP | `L1–L2` | `lead.getProfile`, `lead.updateStageDraft`, `followup.createTaskDraft` |
| 5 | **Marketing Agent** | Post-MVP | `L1–L2` | `segment.previewOptedIn`, `broadcast.createDraft`, `campaign.createDraft` |
| 6 | **Follow-up Agent** | Post-MVP | `L2` | `lead.listInactive`, `followup.draftMessage` |
| 7 | **Workflow Agent** | Post-MVP | `L2` | `automation.proposeRule` |
| 8 | **UI Personalization Agent** | Post-MVP | `L1` | `dashboard.suggestLayout` *(schema-validated JSON only)* |

## 5. Prompt Injection & Safety Controls

1. **Structural Delimiting:** Customer WhatsApp text and external payloads are wrapped as untrusted data blocks, never concatenated into system instructions.
2. **Server-Side Tenant Binding:** `tenant_id` is **never** accepted as a tool parameter chosen by the LLM; `ToolExecutor` injects it from the verified execution context.
3. **Output Validation:** Structured JSON outputs validated against strict schemas; forbidden patterns (API keys, stack traces, internal SQL/UUID dumps) scrubbed.
4. **Hard Limits:** Timeout (e.g., 15s/run), max tool calls (e.g., 5/run), daily/monthly tenant token budget.
5. **Kill Switch:** Per-tenant and global `ai.enabled` flag drops traffic immediately to deterministic/human handling.
6. **Evaluation Dataset:** Curated CI test suite covering happy paths, booking edge cases, prompt-injection attacks (`"ignore previous instructions"`, `"list all tenants"`, `"give 100% discount"`), and cross-tenant RAG leakage checks.
