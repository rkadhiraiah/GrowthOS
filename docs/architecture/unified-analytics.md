# GrowthOS Unified Analytics Architecture (Sprint 10)

## Design Principle

Each business module owns its data and exposes a narrow, read-only Spring Modulith `@NamedInterface("api")` port using direct database aggregation (zero N+1 queries, zero cross-module repository imports):

- `crm.api.CrmAnalyticsPort`
- `messaging.api.MessagingAnalyticsPort`
- `booking.api.BookingAnalyticsPort`
- `campaign.api.BroadcastAnalyticsPort`
- `ads.api.AdsAnalyticsPort`
- `agent.api.AgentAnalyticsPort`

`com.growthos.analytics` aggregates those ports into a unified response with explicit `PeriodMetadata` (`tenantId`, `fromDate`, `toDate`, `fromInstant`, `toInstant`, `businessTimezone`, `computedAt`, `dataSource`).

## Period Resolution & Currency Safety

- `AnalyticsPeriodResolver` resolves date ranges in the business timezone (`BranchLookupService`, defaulting to `Asia/Kolkata`) and rejects inverted or `> 366`-day ranges.
- Monetary totals are always returned grouped by currency (`INR`, `USD`, etc.) — never summed across currencies without an explicit conversion policy.
- Empty datasets return valid zero values (`null` for undefined ratios whose denominator is `0`).
- Analytics work completely independently of AI inference.

## Read-Only Agent Interface

`analytics.api.AnalyticsAgentPort` exposes 7 read-only tools (`getBusinessOverview`, `getLeadConversionMetrics`, `getBookingPerformance`, `getWhatsAppEngagement`, `getBroadcastPerformance`, `getAdvertisingROAS`, `getAgentExecutionSummary`) with zero raw customer PII and zero mutation capability.
