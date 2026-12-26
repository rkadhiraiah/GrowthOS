# GrowthOS — External Integrations & Adapter Architecture

**Document Status:** Baseline v1.0  
**Date:** 2026-12-27  

## 1. Ports & Adapters Mandate

All external paid or rate-limited APIs sit behind Java interfaces (ports) in their owning module. The `local` and `test` Spring profiles **always** bind deterministic mock adapters so development, demos, and CI run offline with **zero paid credentials**.

| Integration | Port Interface | Dev/Test Adapter | Production Adapter | Cost Layer |
| :--- | :--- | :--- | :--- | :--- |
| **WhatsApp Messaging** | `WhatsAppChannelPort` | `MockWhatsAppAdapter` | `MetaWhatsAppCloudAdapter` (Official Graph API) | Tenant / Meta per-delivered-message INR rates (+ GST) |
| **Meta Advertising** | `AdvertisingPlatformPort` | `MockMetaAdsAdapter` | `MetaMarketingApiAdapter` (Read + Draft; Spend gated) | Tenant Ad Account direct |
| **Social Publishing** | `SocialPublishingPort` | `MockSocialAdapter` | `MetaGraphSocialAdapter` (Post-MVP) | Platform rate-limits only |
| **Object Storage** | `ObjectStoragePort` | `LocalFsOrRustFsAdapter` | S3-compatible (**RustFS / SeaweedFS / Managed S3**) | Infra cost |
| **LLM Inference** | `ModelProvider` | `MockModelProvider` / optional `OllamaModelProvider` | Spring AI pluggable cloud providers (BYOK or metered) | Tenant token quota or GPU/CPU infra |
| **Identity / SSO** | Spring Security OAuth2 Resource Server | Dev JWT stub *(blocked in `prod`)* | **Keycloak 26.8.x** OIDC / external IdP | Infra cost |

## 2. Official WhatsApp Business Platform Integration Details

### Inbound Webhook Flow
1. `GET /api/v1/webhooks/whatsapp/{channelKey}` -> verifies `hub.mode=subscribe` & constant-time compare of `hub.verify_token` against stored hash -> returns `hub.challenge`.
2. `POST /api/v1/webhooks/whatsapp/{channelKey}`:
   - Read raw request bytes.
   - Verify `X-Hub-Signature-256` HMAC-SHA256 using decrypted tenant/app secret (constant-time).
   - Resolve `tenant_id` solely from verified `phone_number_id` -> `channel_accounts` lookup.
   - Persist inbound payload & emit event in a single DB transaction (idempotent on `provider_message_id`).
   - Return HTTP `200 OK` within < 2 seconds; heavy work executes asynchronously via RabbitMQ workers.

### Outbound Messaging Policy Enforcement (Inside Adapter Guard)
- **24-Hour Service Window:** Free-form text replies allowed **only** if `now - last_customer_message_at <= 24h`. Outside the window, only `APPROVED` templates are permitted.
- **Consent Check:** `MARKETING` templates require active `OPTED_IN` consent record for `(tenant_id, customer_id, WHATSAPP, MARKETING)`.
- **Retry Policy:** Retry HTTP `429` / `5xx` with capped exponential backoff + jitter; **never** retry `4xx` policy/validation errors (e.g., invalid template or opted-out error).
- **Rate Limits:** Per-account token bucket in Valkey respecting Meta messaging tier throughput.

### Mock WhatsApp Adapter (Local & CI)
- Exposes a dev-only simulator endpoint (`/api/v1/dev/mock-whatsapp/inbound`) to inject realistic customer messages, referral click IDs (`ctwa_clid`), and interactive slot selections.
- Generates deterministic delivery status callbacks (`SENT` -> `DELIVERED` -> `READ`) and logs outbound messages to a local inspection view in the dashboard.
- Strictly annotated `@Profile({"local", "test"})` so it cannot register in production.

## 3. Meta Advertising Integration Rules

- **Strict Separation:** Organic social posts (`social_posts`) and paid ads (`campaigns`) have distinct tables, permissions, and adapters.
- **Spend Safety Gate:** Production adapter refuses `ACTIVE` status transitions unless an `approval_requests` row with `status = 'APPROVED'` signed by `BUSINESS_OWNER` (or authorized approver) exists and matches the exact budget payload hash.
- **Attribution Handling:** Captures `ctwa_clid` / UTM / referral metadata where provided by Meta; never fabricates attribution for direct enquiries (explicitly grouped under `Direct / Unattributed`).

## 4. API-First Contract Strategy

- OpenAPI 3.1 spec drafted in [openapi.yaml](file:///c:/Users/Kadhi/Downloads/GrowthOs/docs/architecture/openapi.yaml) and generated via Springdoc (`/v3/api-docs`) starting Sprint 2.
- TypeScript types generated for the React frontend to catch contract drift during CI.
- Versioning: URI prefix `/api/v1/...`; additive changes only within `v1`.
