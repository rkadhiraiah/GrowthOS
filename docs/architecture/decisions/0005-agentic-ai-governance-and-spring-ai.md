# ADR-0005: Agentic AI Governance, Model Independence & Human Approval Gates

- **Status:** Accepted
- **Date:** 2026-12-27

## Context
AI agents can improve enquiry conversion and operator productivity, but unconstrained LLM agents introduce severe risks: cross-tenant data leakage, prompt injection, hallucinated pricing/availability, unauthorized discounts/ad spend, and unpredictable inference bills.

## Decision
1. Use **Spring AI 2.0.x** behind a `ModelProvider` abstraction supporting pluggable cloud APIs, optional self-hosted **Ollama**, and a deterministic **MockModelProvider** for CI/dev.
2. Implement explicit **Agentic AI Engine** components: `AgentGateway`, `AgentRegistry`, `AgentOrchestrator`, `ToolRegistry` (MCP-compatible schemas), `ToolExecutor`, `PolicyEngine`, `ApprovalService`, `MemoryService` (tenant-scoped `pgvector`), `AgentExecutionRepository`, `AgentAuditService`.
3. Enforce autonomy levels `L0`–`L4` with **mandatory human approval** for `L2`+ sensitive mutations, bulk sends, and ad spend.
4. Forbid direct DB/shell/infra tools for agents; inject `tenant_id` strictly server-side inside `ToolExecutor`.
5. Keep all core business operations functional with AI completely disabled.

## Consequences
- **Positive:** Zero vendor lock-in, deterministic local testing, clear audit trail, safe prompt-injection blast radius.
- **Negative:** Slightly higher upfront scaffolding before enabling autonomous workflows (`L3`/`L4`).
