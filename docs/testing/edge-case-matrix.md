# GrowthOS `v1.0.0-rc.1` — Edge-Case Test Matrix (`EC-001`–`EC-038`)

**Executed Date:** 2026-12-30
**Baseline:** `main` @ `d44361e` (`v1.0.0-rc.1`) + 5 targeted P0 defect fixes (`DEF-EC-01`–`DEF-EC-05`)
**Environment:** Isolated PostgreSQL 17 (`pgvector/pgvector:pg17` Testcontainers + ephemeral `127.0.0.1:5439`), mock adapters only (`growthos-postgres` on `5432` untouched).

| ID | Module | Edge Case | Priority | Status | Evidence / Test |
| :--- | :--- | :--- | :---: | :---: | :--- |
| `EC-001` | Auth | Repeated invalid logins | `P0` | **PASS** | `Sprint11SecurityHardeningIntegrationTest` (`429` + `Retry-After`) |
| `EC-002` | Auth | Expired/logged-out session during mutation | `P0` | **PASS** | `edge-cases-recovery.spec.ts` (`401`, no partial changes) |
| `EC-003` | Auth | Missing/invalid CSRF token | `P0` | **PASS** | `sprint3-auth.spec.ts`, `edge-cases-recovery.spec.ts` (`403`) |
| `EC-004` | Tenant | Tenant switch while navigating/reloading | `P0` | **PASS (Fixed `DEF-EC-05`)** | `edge-cases-recovery.spec.ts` (fixed `sessionStorage` sync + logout cache clear) |
| `EC-005` | Tenant | Forged tenant UUID | `P0` | **PASS** | `edge-cases-recovery.spec.ts`, `cross-tenant-security.spec.ts` (`403`) |
| `EC-006` | Tenant | Membership revoked during operation | `P0` | **PASS** | `EdgeCaseRecoverySecurityIntegrationTest` (`403` immediately after `REVOKED`) |
| `EC-007` | CRM | Concurrent duplicate phone/email creation | `P0` | **PASS** | `EdgeCaseRecoverySecurityIntegrationTest` (`SQLState 23505`, `1×201/1×409`, DB=1) |
| `EC-008` | CRM | Lead linked to archived customer | `P0` | **PASS** | `EdgeCaseRecoverySecurityIntegrationTest` (`409 Conflict`) |
| `EC-009` | CRM | Lead assigned to inactive/revoked member | `P0` | **PASS** | `EdgeCaseRecoverySecurityIntegrationTest` (rejected `400/403/404/409`) |
| `EC-010` | CRM | Simultaneous/invalid lead status changes | `P0` | **PASS (Baseline)** | `LeadStatusTest`, `Sprint4CrmIntegrationTest` (terminal immutability & idempotency) |
| `EC-011` | WhatsApp | Duplicate webhook deliveries | `P0` | **PASS** | `Sprint5WhatsAppIntegrationTest` (idempotency dedup) |
| `EC-012` | WhatsApp | Out-of-order delivery receipts | `P0` | **PASS** | `EdgeCaseRecoverySecurityIntegrationTest` (`READ->DELIVERED->SENT->FAILED` stays `READ`) |
| `EC-013` | WhatsApp | Invalid webhook HMAC signature | `P0` | **PASS** | `WebhookSignatureVerifierTest`, `Sprint5WhatsAppIntegrationTest` (`401` + audit) |
| `EC-014` | WhatsApp | Consent withdrawn immediately before send | `P0` | **PASS** | `Sprint8BroadcastsAutomationIntegrationTest` |
| `EC-015` | WhatsApp | Provider timeout after accept | `P0` | **PASS** | `BroadcastReliabilityIntegrationTest` (`[SIMULATE_AMBIGUOUS_TIMEOUT]` -> `PENDING_RECONCILIATION`, `messageId` linked, 0 blind retries) |
| `EC-016` | Booking | Concurrent duplicate slot booking | `P0` | **PASS** | `Sprint6ServicesBookingsIntegrationTest` (`23P01`, `1×201/1×409`) |
| `EC-017` | Booking | Concurrent booking vs. rescheduling | `P0` | **PASS** | `EdgeCaseRecoverySecurityIntegrationTest` (`23P01`, `1×200/201 + 1×409`) |
| `EC-018` | Booking | DST spring-forward / fall-back slots | `P0` | **PASS** | `SlotGeneratorEdgeCaseTest`, `SlotGeneratorTest` |
| `EC-019` | Booking | Resource unavailable during booking | `P0` | **PASS** | `Sprint6ServicesBookingsIntegrationTest` (time-off & outside-hours `409`) |
| `EC-020` | Broadcast | Worker crash after provider accept | `P0` | **PASS** | `BroadcastReliabilityIntegrationTest` (stale `PROCESSING` lease -> `PENDING_RECONCILIATION`, `WORKER_LOST` attempt, audit logged, 0 duplicate sends) |
| `EC-021` | Broadcast | Approval expires before dispatch | `P0` | **PASS (Fixed `DEF-EC-02`)** | `CampaignApprovalService` expiry check + new `FOR UPDATE` row lock |
| `EC-022` | Broadcast | Campaign modified after approval | `P0` | **PASS** | `Sprint8BroadcastsAutomationIntegrationTest` (hash invalidation) |
| `EC-023` | Broadcast | Opt-out during queued dispatch | `P0` | **PASS** | `Sprint8BroadcastsAutomationIntegrationTest` (`SKIPPED_CONSENT_WITHDRAWN`) |
| `EC-024` | Ads | Campaign budget modified after approval | `P0` | **PASS (Fixed `DEF-EC-02`)** | `Sprint9MetaAdsAttributionIntegrationTest` + new `FOR UPDATE` row lock |
| `EC-025` | Ads | Duplicate conversion event | `P0` | **PASS** | `Sprint9MetaAdsAttributionIntegrationTest` (idempotent conversion dedup) |
| `EC-026` | Ads | Incomplete provider insights | `P1` | **PASS** | `AdAnalyticsServiceTest` (zero-division safe; no fabricated metrics) |
| `EC-027` | Agentic AI | Tool args modified after approval | `P0` | **PASS** | `Sprint7AgenticAiIntegrationTest` (SHA-256 tamper block `409`) |
| `EC-028` | Agentic AI | Simultaneous agent approval race | `P0` | **PASS (Fixed `DEF-EC-01`)** | `EdgeCaseRecoverySecurityIntegrationTest` (`FOR UPDATE` lock -> `1×200/1×409`, 1 booking) |
| `EC-029` | Agentic AI | Model timeout / missing provider | `P0` | **PASS (Baseline)** | `AgentOrchestrator` marks `MODEL_PROVIDER_MISSING` cleanly; core booking unaffected |
| `EC-030` | Agentic AI | Prompt injection in customer input | `P0` | **PASS** | `MockModelProviderTest`, `Sprint7AgenticAiIntegrationTest` (`PROMPT_INJECTION_BLOCKED`) |
| `EC-031` | Analytics | No data for selected period | `P1` | **PASS** | `Sprint10AnalyticsDashboardIntegrationTest` (zeroed response) |
| `EC-032` | Analytics | Mixed currencies | `P0` | **PASS** | `Sprint4`/`Sprint9`/`Sprint10` integration tests (strictly separated) |
| `EC-033` | Analytics | Concurrent dashboard edits | `P1` | **PASS** | `EdgeCaseRecoverySecurityIntegrationTest` (`expectedVersion` -> `1×200/1×409`) |
| `EC-034` | Infra | PostgreSQL outage & tx rollback | `P0` | **PASS (Fixed `DEF-EC-04`)** | Live `docker pause` -> `/actuator/health/readiness` **`503`** -> unpause **`200 UP`**; tx rollback atomic |
| `EC-035` | Infra | App restart with queued jobs | `P0` | **PASS** | `BroadcastReliabilityIntegrationTest` (queued jobs resume safely, consent rechecked) + live backend JVM kill/restart (`pre_tenants=14 post_tenants=14`) |
| `EC-036` | Infra | Populated multi-tenant backup/restore | `P0` | **PASS** | `14,12,10,6,3,173,9` exact parity + tampered `.sha256` rejected (`elapsed_ms=7915`) |
| `EC-037` | Security | Forged `X-Forwarded-For` headers | `P0` | **PASS** | `TrustedClientIpResolverTest`, `Sprint11SecurityHardeningIntegrationTest`, live Nginx test |
| `EC-038` | Security | Malformed JSON / invalid UUID / extremes | `P0` | **PASS (Fixed `DEF-EC-03`)** | `EdgeCaseRecoverySecurityIntegrationTest` (`400` Problem JSON, no stack trace) |

## Summary
- **Total identified:** **38** scenarios (`EC-001`–`EC-038`).
- **Directly verified `PASS`:** **38 / 38** (mock/isolated test infrastructure; live Meta Cloud API not invoked).
- **Partial:** **0 / 38**.
- **Failed / Unresolved P0 functional reliability:** **0**.
- **Trivy fixable HIGH/CRITICAL CVEs:** **`43 → 0`** (`alpine 3.24.4`: `0`; `app/app.jar`: `0`; `TRIVY_EXIT=0` after Spring Boot `4.0.11` + `apk upgrade --no-cache`).
- **Real defects caught & fixed:** **5 P0 defects** (`DEF-EC-01`..`DEF-EC-05`) + **`EC-015`/`EC-020`/`EC-035` stale-lock recovery & `AMBIGUOUS_OUTCOME` correlation fixes**.
