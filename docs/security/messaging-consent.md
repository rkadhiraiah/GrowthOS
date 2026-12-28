# GrowthOS — Messaging Security & Consent Controls

**Document Status:** Implemented (Sprint 5)  
**Date:** 2026-12-28  
**Requirements:** `CMP-001`, `CMP-002`, `CMP-004`, `SEC-002`, `SEC-003`, `SEC-004`, `NFR-001`, `NFR-008`

---

## 1. Secret & Credential Protection (`SEC-003`)

- Channel `access_token` and `app_secret` values are **write-only**: API responses expose only boolean flags (`hasAccessToken`, `hasAppSecret`).
- Secrets are encrypted at rest with **AES-256-GCM** via `SecretCipher` (`encrypted_access_token`, `encrypted_app_secret`).
- Webhook `verify_token` values are never stored in plaintext — only SHA-256 hex hashes (`verify_token_hash`).
- Production (`prod` profile) fails fast if `GROWTHOS_ENCRYPTION_KEY` is missing; non-production profiles generate an ephemeral in-memory key with a startup warning log.
- Raw credentials and customer message bodies are never written to application logs or audit metadata.

---

## 2. Webhook Integrity & Tenant Isolation (`SEC-002`, `SEC-004`)

- Raw request bytes are verified against `X-Hub-Signature-256` (`HMAC-SHA256`) using constant-time comparison **before** JSON deserialization.
- Payload-supplied tenant identifiers are ignored; tenant scope is resolved exclusively via `channel_connections.channel_key` and checked against `metadata.phone_number_id`.
- Every messaging table carries `tenant_id NOT NULL` and composite `(tenant_id, id)` foreign keys preventing cross-tenant references directly in PostgreSQL (`V4__sprint5_whatsapp_messaging.sql`).
- Cross-tenant API calls to channels, conversations, messages, templates, or consents return `403`/`404`.

---

## 3. Consent Lifecycle & Opt-Out Enforcement (`CMP-001`, `CMP-004`)

- `customer_consents` is **append-only**: every opt-in, withdrawal, or opt-out creates a timestamped, tenant-scoped evidence row (`customer_id`, `channel`, `category`, `status`, `suppressed`, `source`, `evidence_note`, `recorded_by_user_id`, `recorded_at`).
- Supported categories: `MARKETING`, `UTILITY`.
- Supported statuses: `OPTED_IN` (`suppressed = false`), `WITHDRAWN` (`suppressed = true`), `OPTED_OUT` (`suppressed = true`).
- Marketing outbound sends query the latest consent record for `(tenant_id, customer_id, 'WHATSAPP', 'MARKETING')`. Missing, withdrawn, or opted-out records cause the send to be rejected (`409 Conflict`) and audited (`MARKETING_SEND_BLOCKED_NO_CONSENT`).
- Inbound messages matching opt-out keywords (`STOP`, `UNSUBSCRIBE`, `OPTOUT`, `OPT OUT`, `QUIT`, `CANCEL PROMO`) deterministically append an `OPTED_OUT` / `suppressed = true` record, emit `ConsentWithdrawn`, and audit the withdrawal immediately without AI.

---

## 4. Compliance Alignment Notes (India DPDP Act 2023 & Meta Policy)

- **Purpose-bound consent:** Captures `channel`, `category`, `source`, and `evidence_note` so businesses can substantiate opt-ins before promotional messaging.
- **Right to withdraw:** Opt-outs take effect immediately on receipt and suppress future `MARKETING` sends.
- **24-hour messaging window:** Non-template messages outside Meta's 24-hour customer service window are blocked server-side (`409 Conflict`), requiring an `APPROVED` template.
- **Data retention:** `webhook_events` records carry a `retention_until` timestamp (30 days default) to support scheduled cleanup jobs in Sprint 11 hardening.
- **Disclaimer:** Technical controls support compliance readiness; each business remains responsible for legal review, privacy notices, Meta template approval, and India DPDP Act 2023 operational obligations.
