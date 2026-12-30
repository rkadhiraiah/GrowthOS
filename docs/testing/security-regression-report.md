# GrowthOS `v1.0.0-rc.1` — Security Regression Report

**Executed Date:** 2026-12-30
**Baseline:** `main` @ `d44361e` + Sprint 11 (`SEC-S11-01`..`09`) + Edge-Case Hardening (`DEF-EC-01`–`DEF-EC-05`)

## 1. Controls Re-Verified

| Security Area | Result | Evidence |
| :--- | :---: | :--- |
| Cross-tenant access across all 8 business modules | **PASS** | `Sprint11SecurityHardeningIntegrationTest`, `cross-tenant-security.spec.ts` |
| Immediate membership revocation (`EC-006`) | **PASS** | `EdgeCaseRecoverySecurityIntegrationTest` (`REVOKED` -> `403` on next call) |
| Inactive/revoked lead assignee blocked (`EC-009`) | **PASS** | `EdgeCaseRecoverySecurityIntegrationTest` |
| Forged tenant UUID denied (`EC-005`) | **PASS** | `edge-cases-recovery.spec.ts` (`403`) |
| Missing CSRF rejected (`EC-003`) | **PASS** | `sprint3-auth.spec.ts`, `edge-cases-recovery.spec.ts` (`403`) |
| Post-logout stale session blocked (`EC-002`) | **PASS** | `edge-cases-recovery.spec.ts`, `sprint12-pilot-journey.spec.ts` (`401`) |
| `X-Forwarded-For` spoofing blocked (`EC-037`, `SEC-S11-08`) | **PASS** | `TrustedClientIpResolverTest` (6/6), `Sprint11SecurityHardeningIntegrationTest`, live Nginx echo test |
| Malformed input & oversized upload errors (`EC-038`) | **PASS (Fixed `DEF-EC-03`)** | `GlobalExceptionHandler` returns `400` / `409` / `413` Problem JSON without stack traces |
| Agent approval tamper, replay & race (`EC-027`, `EC-028`) | **PASS (Fixed `DEF-EC-01`)** | `FOR UPDATE` row lock + SHA-256 argument hash |
| CSV formula injection neutralization | **PASS** | `ReportExportServiceTest` |
| Webhook HMAC-SHA256 verification (`EC-013`) | **PASS** | `WebhookSignatureVerifierTest`, `Sprint5WhatsAppIntegrationTest` |
| Live messaging & ad spend disabled by default | **PASS** | `growthos.broadcast.live-enabled=false`, `growthos.ads.live-enabled=false` |

## 2. Residual Accepted / Post-MVP Security Items
- `SEC-S11-06` (`LOW`): Single-instance `InMemoryRateLimiter` (swap for Valkey/Redis before scaling past 1 backend replica).
- `SEC-S11-07` (`LOW`): PostgreSQL Row-Level Security (RLS) defense-in-depth planned post-MVP.
- `Trivy` container CVE scanning recommended in CI before public internet GA.
