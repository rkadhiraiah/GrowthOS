# GrowthOS Meta Advertising Engine Architecture (Sprint 9)

## Overview

The **Meta Advertising Engine** lives in `com.growthos.ads` inside the GrowthOS Spring Modulith modular monolith. Organic social publishing drafts (`social_post_drafts` via `/social/posts`) are intentionally separated from paid advertising operations.

## Core Components

- `MetaAdsAdapter` — provider abstraction for official Meta Marketing API operations.
- `MockMetaAdsAdapter` — zero-cost deterministic adapter for local development, tests, and CI (`MOCK_META_ADS`).
- `MetaCloudAdsAdapter` — official Meta Marketing API shell hard-gated by `growthos.ads.live-enabled=false` by default.
- `AdAccountService` — tenant-scoped connections (AES-256-GCM encrypted tokens, write-only masked responses) and ad accounts.
- `AdSyncService` — idempotent account, campaign, and insight synchronization tracked in `ad_sync_jobs`.
- `AdApprovalService` — immutable SHA-256 approval snapshots binding account, objective, budget, audience, placements, creative, and schedule; invalidates approvals on material edits and blocks replay attempts.
- `AdCampaignService` — controlled lifecycle (`DRAFT → PENDING_APPROVAL → APPROVED → ACTIVE / PAUSED`), live-spend safety gate, and snapshot integrity verification immediately before activation.
- `AdInsightsService` & `AdAnalyticsService` — provider-reported/mock metrics (`impressions`, `clicks`, `spend`, `CTR`, `CPC`) combined with GrowthOS-observed conversions (`CPL`, `CPB`, `revenue`, `ROAS`), strictly separated by currency with zero division-by-zero errors.
- `AdsAgentPort` — agent-ready interface allowing AI agents to read metrics, prepare `DRAFT` campaigns, and recommend budget changes (`requiresHumanApproval=true`). Agents can never activate paid spend autonomously.
