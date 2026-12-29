# GrowthOS Dashboard Customization Architecture (Sprint 10)

## Predefined Templates (Seeded via Flyway `V9`)

1. `SERVICE_BUSINESS` — Appointments, booking conversion, revenue, CRM pipeline, WhatsApp engagement, AI activity.
2. `RETAIL_BUSINESS` — Customer growth, lead funnel, broadcast reach, WhatsApp summary, Meta Ads outcomes.
3. `MARKETING_AGENCY` — Ad spend & ROAS, attributed conversions, broadcasts, lead conversion.
4. `EXECUTIVE_OVERVIEW` — Cross-module executive KPIs across all 6 business domains.

## Widget Registry & Safety Validation

- Approved widget types: `KPI_CARD`, `LINE_CHART`, `BAR_CHART`, `PIE_CHART`, `FUNNEL`, `DATA_TABLE`, `STATUS_SUMMARY`, `ACTIVITY_FEED`.
- Approved metric keys: `crm.customers`, `crm.leads_by_status`, `messaging.summary`, `bookings.summary`, `bookings.revenue`, `broadcasts.summary`, `ads.summary`, `ads.roas`, `ads.conversions`, `agents.summary`.
- `DashboardLayoutValidator` strictly rejects unknown widget types, invalid metric keys, out-of-range grid spans (`colSpan` 1–12, `rowSpan` 1–4), and unsafe `configJson` keys (`sql`, `script`, `html`, etc.).

## Persistence, Visibility & Concurrency

- Stored in `dashboards` (with JPA `@Version` optimistic locking returning `409 Conflict` on stale concurrent updates) and `dashboard_widgets`.
- Visibility modes: `PRIVATE`, `ROLE_BASED`, `TENANT_SHARED` (creating shared dashboards requires manager/owner role).
- Per-widget `allowed_roles_json` enforces role-based visibility during API serialization.
- CSV report exports (`ReportExportService`) require manager role, contain zero raw customer PII, and neutralize spreadsheet formula injection (`=`, `+`, `-`, `@`).
