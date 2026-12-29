# GrowthOS Broadcast Engine Architecture (Sprint 8)

## Overview

The **Broadcast Engine** lives in `com.growthos.campaign` inside the GrowthOS Spring Modulith application. It executes consent-based WhatsApp marketing campaigns with deterministic approvals, PostgreSQL-backed durable jobs, bounded retries, dead-letter monitoring, and zero live sending by default.

## Module Boundaries

- `campaign` consumes:
  - `crm.api.CrmAudiencePort` (read-only structured audience filtering; zero arbitrary SQL)
  - `messaging.api.BroadcastMessagingPort` (channel/template lookup, live marketing consent check, idempotent dispatch, delivery status reconciliation)
  - `tenant.api.TenantAuthorizationService` (server-side RBAC and cross-tenant isolation)
  - `shared.audit.AuditService`, `shared.crypto.SecretCipher`
- `campaign.api.BroadcastAgentPort` exposes draft-only preparation for future Agentic AI or workflow callers. It never approves, schedules, or bypasses consent, spending, or rate limits.

## Campaign Lifecycle

`DRAFT → PENDING_APPROVAL → APPROVED → SCHEDULED → RUNNING → COMPLETED`

Additional states: `REJECTED`, `PAUSED`, `CANCELLED`, `FAILED`.

### Approval Snapshot Integrity

- Submitting a campaign evaluates eligible recipients, checks `maxRecipients` and `spendingLimitMinor`, builds a canonical JSON snapshot (campaign, segment, channel, template, params, limits, schedule, estimate), and hashes it with SHA-256.
- Any material edit (`PATCH /broadcasts/{id}`) invalidates open/approved approvals and returns the campaign to `DRAFT`.
- Finalized approval decisions cannot be replayed (`409 Conflict` + `BROADCAST_APPROVAL_REPLAY_BLOCKED` security event).

## Durable Dispatch Engine

- Backed by PostgreSQL tables `broadcast_recipients`, `dispatch_jobs`, `dispatch_attempts`, and `dead_letter_jobs`.
- Workers claim due jobs using `FOR UPDATE SKIP LOCKED` (`DispatchJobRepository.claimDueJobsForCampaign`), guaranteeing at-most-once claiming across concurrent worker threads.
- **Consent Recheck:** `DispatchWorker` and `DefaultBroadcastMessagingPort` both re-verify active `MARKETING` consent immediately before sending. Opt-outs after approval/scheduling transition to `SKIPPED_CONSENT_WITHDRAWN` with zero outbound message persisted.
- **Ambiguous Provider Outcomes:** Network/timeout exceptions are recorded as `PENDING_RECONCILIATION` and are **never** retried blindly to prevent duplicate customer messages.
- **Bounded Retries:** `RetryPolicy` applies exponential backoff (5s → 10s → 20s … capped at 300s). Exhausted or non-retryable failures enter `dead_letter_jobs` for manager review.

## Live Sending Safety Gate

- `growthos.broadcast.live-enabled` defaults to `false`.
- `META_CLOUD` broadcast sends are hard-blocked with `LIVE_SEND_DISABLED` unless explicitly enabled by deployment configuration. Local development and CI exclusively use `MockWhatsAppAdapter`.
