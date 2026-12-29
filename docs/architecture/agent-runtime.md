# GrowthOS — Agentic AI Runtime Architecture

**Document Status:** Implemented (Sprint 7)  
**Date:** 2026-12-28  
**Requirements:** `GOS-010`, `GOS-011`, `GOS-012`, `NFR-001`, `NFR-005`, `NFR-006`, `NFR-007`, `NFR-008`, `NFR-009`

---

## 1. Design Goals

GrowthOS embeds an **Agentic AI Engine** inside the existing Spring Modulith modular monolith (`com.growthos.agent`) — **not** as a separate microservice and **never** bypassing existing Business Engine authorization or PostgreSQL constraints.

- **Model-provider independence (`NFR-006`):** `ModelProvider` abstracts intent/decision calls. Sprint 7 ships a deterministic `MockModelProvider` (`mock-deterministic-v1`) requiring zero paid APIs or running Ollama daemon (`NFR-009`).
- **AI remains optional (`NFR-007`):** CRM, WhatsApp messaging, service catalogue, and booking engines function identically with agents disabled or unavailable.
- **Zero direct DB access:** Agents interact with business modules exclusively via Spring Modulith `@NamedInterface("api")` ports (`BookingAgentPort`, `BranchLookupService`, `TenantAuthorizationService`).

---

## 2. Core Components

| Component | Responsibility |
| :--- | :--- |
| `AgentGateway` | Single entry point validating tenant membership, `Idempotency-Key`, correlation ID, and starting execution |
| `AgentRegistry` | Tenant-scoped agent definitions (`booking-agent` auto-provisioned at `L2` with approval required on writes) |
| `ModelProvider` / `MockModelProvider` | Pluggable model inference contract with deterministic local implementation & prompt-injection detection |
| `ToolRegistry` | MCP-compatible catalog of 7 Booking Agent tools with permission tiers and JSON schemas |
| `AgentPolicyEngine` | Evaluates `ALLOW`, `REQUIRE_APPROVAL`, or `DENY` based on allowlist, autonomy, budgets, and tenant scope |
| `ToolExecutor` | Redacts/hashes arguments, invokes authorized `BookingAgentPort`, persists `agent_tool_calls` with latency |
| `ApprovalService` | Manages immutable SHA-256-bound human approvals, expiration, replay blocking, and single-execution guarantee |
| `AgentMemoryService` | Tenant-scoped key/value conversation context with optional TTL expiration |
| `AgentExecutionService` | Execution state machine, tool-call queries, and token/cost usage summaries |
| `AgentOrchestrator` | Coordinates Booking Agent (`searchServices` -> `getAvailableSlots` -> `prepareBooking` -> approval -> `createBooking`) |
| `AgentAuditService` | Redacted wrapper over `shared.audit.AuditService` |
| `AgentEvaluationService` | Fixed 8-case booking & prompt-injection evaluation suite persisted in `agent_evaluations` |

---

## 3. Execution & Approval State Machines

- **Execution statuses:** `CREATED` -> `RUNNING` -> `WAITING_FOR_APPROVAL` -> `COMPLETED` / `FAILED` / `CANCELLED`.
- **Approval statuses:** `PENDING` -> `APPROVED` / `REJECTED` / `EXPIRED`.
- Every execution carries max tool calls (`8`), max model calls (`4`), max tokens (`4000`), max duration (`30s`), correlation ID, authenticated actor, and tenant context.

---

## 4. Booking Agent Tools (`BookingAgentPort`)

| Tool | Permission Tier | Default Policy (`L2`) | Business Port Method |
| :--- | :--- | :--- | :--- |
| `searchServices` | `READ` | `ALLOW` | `BookingAgentPort.searchServices` |
| `getAvailableSlots` | `READ` | `ALLOW` | `BookingAgentPort.getAvailableSlots` |
| `getBookingDetails` | `READ` | `ALLOW` | `BookingAgentPort.getBookingDetails` |
| `prepareBooking` | `PREPARE` | `ALLOW` | Validates & formats proposal (read-only) |
| `createBooking` | `AUTHORIZED_WRITE` | `REQUIRE_APPROVAL` | `BookingAgentPort.createBooking` |
| `rescheduleBooking` | `SENSITIVE_WRITE` | `REQUIRE_APPROVAL` (always) | `BookingAgentPort.rescheduleBooking` |
| `cancelBooking` | `SENSITIVE_WRITE` | `REQUIRE_APPROVAL` (always) | `BookingAgentPort.cancelBooking` |

---

## 5. Known Limitations & Future Extensions

- Optional live Spring AI / Ollama / cloud BYOK `ModelProvider` adapters and `pgvector` semantic memory (`S7-14`, `S7-15`) are deferred; Sprint 7 proves the runtime end-to-end with `MockModelProvider` at ₹0 inference cost.
- Multi-agent orchestration (`GOS-018`) and WhatsApp autonomous reply workflows follow in later sprints.
- All token costs recorded in `agent_usage` are marked `is_estimated = true`.
