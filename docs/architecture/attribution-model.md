# GrowthOS Deterministic Attribution Model (Sprint 9)

## Attribution Chain

`Ad Campaign → Customer Enquiry → CRM Lead → Booking → Confirmed Revenue`

## Confidence Levels

- **`CONFIRMED`:** Deterministic referral identifier captured (`ctwa_clid`, `provider_ad_id`, or `lead_form_id`).
- **`ESTIMATED`:** Attributed using softer metadata (e.g., UTM parameters or manual association without click/ad ID).
- **Organic / Unattributed:** Bookings for customers with no `lead_attributions` record never generate fabricated advertising conversions.

## Event Flow & Idempotency

1. `POST /api/v1/tenants/{tenantId}/ads/attribution` creates one `lead_attributions` row per `(tenant_id, lead_id)` and an idempotent `LEAD_CAPTURED` row in `conversion_events`.
2. `AttributionService` subscribes post-commit (`@TransactionalEventListener(phase = AFTER_COMMIT)`, `REQUIRES_NEW`) to:
   - `BookingEvents.BookingCreated` → `BOOKING_CREATED` (`ESTIMATED`)
   - `BookingEvents.BookingConfirmed` → `BOOKING_CONFIRMED` (`CONFIRMED` when lead attribution is `CONFIRMED`)
   - `BookingEvents.BookingCompleted` → `BOOKING_COMPLETED`
3. Every conversion event uses a tenant-scoped idempotency key (`conv:booking:{bookingId}:{eventType}`) enforced by PostgreSQL `UNIQUE` constraints.
4. `AdAnalyticsService` aggregates monetary metrics strictly by `currency`, distinguishing `confirmedRevenueMinor` from `estimatedRevenueMinor` and returning `null` for ratios whose denominator is `0`.
