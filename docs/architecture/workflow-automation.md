# GrowthOS Workflow Automation Architecture (Sprint 8)

## Overview

The **Automation Engine** lives in `com.growthos.automation` inside the GrowthOS modular monolith. It runs deterministic, allowlisted event-driven workflows with full step auditing and zero arbitrary code execution.

## Supported Triggers (Allowlist)

- `LEAD_CREATED` (post-commit from `WhatsAppEvents.LeadCaptured`)
- `LEAD_STATUS_CHANGED`
- `BOOKING_CREATED` (post-commit from `BookingEvents.BookingCreated`)
- `BOOKING_CONFIRMED` (post-commit from `BookingEvents.BookingConfirmed`)
- `BOOKING_CANCELLED` (post-commit from `BookingEvents.BookingCancelled`)
- `CONSENT_WITHDRAWN` (post-commit from `WhatsAppEvents.ConsentWithdrawn`)

## Supported Actions (Allowlist)

- `CREATE_TASK`
- `RECORD_ACTIVITY`
- `PREPARE_MESSAGE` (flags `requiresHumanApproval=true`)
- `REQUEST_APPROVAL` (flags `requiresHumanApproval=true`)
- `SCHEDULE_NOTIFICATION`

Arbitrary scripts, expressions, shell commands, or user-supplied SQL are strictly rejected (`400 Bad Request`).

## Transaction Isolation

Domain event listeners use `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` with `@Transactional(propagation = Propagation.REQUIRES_NEW)` so workflow execution never rolls back or delays booking or consent transactions.

## Persistence & Audit

- `workflow_definitions` (tenant-scoped rules + enabled toggle)
- `workflow_executions` (execution status: `RUNNING`, `SUCCEEDED`, `AWAITING_APPROVAL`, `FAILED`, `SKIPPED`)
- `workflow_steps` (per-step deterministic execution log)
- Every create, toggle, and execution emits an audit record via `AuditService`.
