# GrowthOS — WhatsApp Business Integration Architecture

**Document Status:** Implemented (Sprint 5)  
**Date:** 2026-12-28  
**Requirements:** `GOS-004`, `GOS-005`, `NFR-001`, `NFR-002`, `NFR-004`, `NFR-007`, `NFR-009`, `CMP-001`, `CMP-004`

---

## 1. Provider Abstraction (`WhatsAppAdapter`)

GrowthOS enforces official Meta WhatsApp Business Platform APIs exclusively. Unofficial browser scraping, session emulation, and policy bypasses are prohibited.

| Implementation | Provider Code | Purpose | External Calls |
| :--- | :--- | :--- | :--- |
| `MockWhatsAppAdapter` | `MOCK_WHATSAPP` | Local development, CI, and automated testing (`NFR-009`) | None (deterministic in-memory simulation) |
| `MetaWhatsAppAdapter` | `META_CLOUD` | Official Meta Graph API Cloud integration (configurable `apiVersion`, default `v22.0`) | `POST https://graph.facebook.com/{apiVersion}/{phoneNumberId}/messages` |

`WhatsAppAdapter` defines:
- `providerCode()` — registry lookup key.
- `sendMessage(SendCommand)` — returns `SendResult` (`success`, `providerMessageId`, `errorCode`, `errorMessage`, `retryable`).
- Outbound retries execute **once** for retryable transient provider errors (`429` / `5xx`) in Sprint 5; exponential backoff + DLQ orchestration expand in Sprint 8 (`NFR-004`).

---

## 2. Webhook Security & Idempotency (`WhatsAppWebhookController`)

Endpoint: `/api/v1/webhooks/whatsapp/{channelKey}` (exempt from session auth and CSRF solely because it is a machine-to-machine HMAC-authenticated webhook).

1. **Verification Handshake (`GET`):**
   - Validates `hub.mode=subscribe` and compares SHA-256 hash of `hub.verify_token` against `channel_connections.verify_token_hash` using constant-time equality (`MessageDigest.isEqual`).
   - Returns `200 text/plain` with `hub.challenge`, or `403`.
2. **Inbound Processing (`POST`):**
   - Reads the **raw byte body** (`byte[]`) before JSON parsing.
   - Decrypts the channel's `encrypted_app_secret` via AES-256-GCM (`SecretCipher`).
   - Verifies `X-Hub-Signature-256` (`sha256=<hex>`) in constant time. Rejects invalid/missing signatures with `401`, logs a warning (without credentials or message body), and writes `WEBHOOK_SIGNATURE_INVALID` to `audit_logs` via `REQUIRES_NEW`.
   - Never trusts any `tenant_id` in the webhook JSON payload; tenant context is resolved strictly from `channel_connections` and cross-checked against `metadata.phone_number_id` (`WEBHOOK_PHONE_MISMATCH` rejected).
   - Stores idempotency keys (`msg:{wamid}` and `status:{wamid}:{status}`) in `webhook_events` with a unique `(channel_connection_id, idempotency_key)` constraint and 30-day retention window (`retention_until`). Duplicate deliveries are counted and ignored safely (`NFR-002`).

---

## 3. Inbound & Outbound Flows

### Inbound Flow
1. Verify HMAC signature and resolve tenant via `channel_connections`.
2. Normalize sender phone (`PhoneNormalizer`).
3. Match or create CRM customer via Spring Modulith named interface `com.growthos.crm.api.CrmMessagingPort` (zero direct access to CRM repositories).
4. Find or create `conversations` row scoped by `(tenant_id, channel_connection_id, customer_id)`.
5. If a **new** conversation arrives and `auto_create_lead = true`, create a CRM lead with `source = "WhatsApp"` via `CrmMessagingPort.createLeadFromInbound`.
6. Persist `messages` row (`direction = INBOUND`, `status = DELIVERED`).
7. Deterministically check opt-out keywords (`STOP`, `UNSUBSCRIBE`, `OPTOUT`, `OPT OUT`, `QUIT`, `CANCEL PROMO`) and append a suppressed `customer_consents` row when matched (no AI required, `NFR-007`).
8. Publish Spring domain events (`CustomerIdentified`, `ConversationStarted`, `LeadCaptured`, `MessageReceived`, and `ConsentWithdrawn` when opted out).

### Outbound Flow
1. Support optional `Idempotency-Key` header (unique partial index `(tenant_id, idempotency_key)` prevents duplicate sends).
2. Enforce **24-hour customer service window**: free-form `TEXT` messages are rejected with `409 Conflict` when `last_customer_message_at` is missing or older than 24 hours.
3. Enforce **approved template** requirement for `TEMPLATE` messages (`approval_status = APPROVED`).
4. Enforce **marketing consent**: `MARKETING` messages require latest `customer_consents` row to be `OPTED_IN` and `suppressed = false`; otherwise blocked (`409`) and audited (`MARKETING_SEND_BLOCKED_NO_CONSENT`).
5. Dispatch via `WhatsAppAdapter`, persist delivery event (`SENT` / `FAILED`), record `messaging_usage` cost estimate (`is_estimated = true`), and emit `MessageSent` or `MessageFailed`.

### Delivery Receipts
- Status transitions are monotonic (`QUEUED` -> `SENT` -> `DELIVERED` -> `READ`, with `FAILED` recorded if terminal failure arrives) and captured append-only in `message_delivery_events`.

---

## 4. CRM Module Integration (Spring Modulith)

`messaging` never imports `crm.internal.*` or accesses CRM repositories. All CRM calls go through `@NamedInterface("api")`:
- `CrmMessagingPort.findOrCreateCustomerByPhone(tenantId, normalizedPhone, displayName, source)`
- `CrmMessagingPort.findCustomer(tenantId, customerId)`
- `CrmMessagingPort.createLeadFromInbound(tenantId, customerId, title, description, source)`

---

## 5. Agentic AI Readiness (Events Only in Sprint 5)

No AI inference or autonomous message sending runs in Sprint 5 (`NFR-007`). Future Sprint 7 agents subscribe to the exposed `com.growthos.messaging.api.WhatsAppEvents` contract:

- `MessageReceived`
- `ConversationStarted`
- `CustomerIdentified`
- `LeadCaptured`
- `MessageSent`
- `MessageDelivered`
- `MessageFailed`
- `ConsentWithdrawn`

All future agent outbound actions will pass through `PolicyEngine` and `ApprovalService` (`NFR-005`).

---

## 6. Local Mock Setup & Known Limitations

1. Start the backend (`dev` profile) and frontend (`apps/web`).
2. Sign in, open **Conversations -> Channels & Templates**, and connect a `MOCK_WHATSAPP` channel (no Meta credentials required).
3. Use the **Simulate Inbound Message** banner in **Inbox** to inject customer enquiries or test `STOP` opt-out suppression.
4. **Known Sprint 5 limitations:**
   - Inbound simulation is blocked automatically when `prod` profile is active.
   - `META_CLOUD` live delivery has not been executed against real Meta WABA credentials (requires verified Meta Business account & paid conversation budget).
   - Bulk broadcast scheduling, RabbitMQ async dispatch, exponential backoff DLQ, and media attachment uploads are deferred to Sprint 8 (`GOS-013`).
   - Cost ledger figures are estimates in minor currency units (`INR` paise defaults) and **do not** represent live Meta invoices.
