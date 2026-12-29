# GrowthOS Advertising Approval & Spend Policy

## Mandatory Controls

1. **Zero Autonomous Ad Spend:** Live `META_CLOUD_ADS` spending is hard-disabled by default (`growthos.ads.live-enabled=false`). AI agents (`AdsAgentPort`) may only read metrics, prepare `DRAFT` campaigns, and recommend adjustments with `requiresHumanApproval=true`.
2. **Immutable Human Approval Snapshots:** Submitting a campaign hashes account, objective, budget type/amount, currency, audience, placements, creative, destination URL, and schedule using canonical JSON + SHA-256.
3. **Invalidation & Replay Prevention:** Any material `PATCH` edit to a `PENDING_APPROVAL`, `APPROVED`, or `ACTIVE` campaign resets status to `DRAFT` and invalidates open approvals. Replaying a finalized approval returns `409 Conflict` and records `AD_APPROVAL_REPLAY_BLOCKED`.
4. **Account Daily Spend Cap:** Daily campaign budgets exceeding `ad_accounts.daily_spend_cap_minor` are blocked at submission.
5. **Credential Protection:** `accessToken` and `appSecret` are AES-256-GCM encrypted at rest via `SecretCipher`. API responses expose only boolean presence flags (`hasAccessToken`, `hasAppSecret`).
6. **RBAC & Tenant Isolation:** Connection, sync, draft mutation, approval, activation, pause, and attribution require manager role; cross-tenant requests return `403 Forbidden` (or `404` on foreign resource lookup).
