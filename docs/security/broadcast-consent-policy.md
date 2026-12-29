# GrowthOS Broadcast Consent & Safety Policy

## Core Rules

1. **Explicit Marketing Consent Required:** Only active customers with a valid phone number and an active `WHATSAPP` + `MARKETING` opt-in (`customer_consents`) are eligible for broadcast campaigns.
2. **Double Verification (Approval + Dispatch):** Consent is verified during segment preview/submission **and rechecked immediately before every send**. Contacts who opt out after campaign approval are skipped (`SKIPPED_CONSENT_WITHDRAWN`).
3. **Approved Templates Only:** Draft creation, approval submission, and scheduling reject templates whose `approval_status` is not `APPROVED`.
4. **Immutable Human Approval:** Managers must explicitly approve a SHA-256 snapshot binding audience, template, parameters, channel, recipient cap, rate limit, spending cap, and schedule. Material edits invalidate approval.
5. **No Unsolicited Live Sending:** `growthos.broadcast.live-enabled=false` by default prevents accidental production Meta API charges or unsolicited messages during development, staging, or automated tests.
6. **Zero Arbitrary SQL or Code:** Segment filters validate strictly against an allowlist (`customerStatus`, `customerSource`, `leadStatus`, `leadSource`, `consentStatus`, `createdAfter`, `createdBefore`). Workflow automation enforces strict trigger/action allowlists.
7. **Idempotency & Spend Controls:** Every recipient dispatch uses idempotency key `broadcast:{campaignId}:{customerId}` enforced by PostgreSQL unique constraints, plus per-campaign `max_recipients`, `rate_limit_per_minute`, and `spending_limit_minor`.
8. **Audit Trail:** Blocked sends (`BROADCAST_SEND_BLOCKED_NO_CONSENT`, `BROADCAST_RECIPIENT_SKIPPED_CONSENT`), replay attempts (`BROADCAST_APPROVAL_REPLAY_BLOCKED`), hash mismatches, edits that invalidate approvals, and dead-letter resolutions are recorded in `audit_logs`.
