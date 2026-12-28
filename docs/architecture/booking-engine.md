# GrowthOS — Service Catalogue & Booking Engine Architecture

**Document Status:** Implemented (Sprint 6)
**Date:** 2026-12-28
**Requirements:** `GOS-006`, `GOS-007`, `NFR-001`, `NFR-003`, `NFR-007`, `NFR-008`, `NFR-009`

---

## 1. Architecture & Module Boundaries

`com.growthos.booking` operates deterministically with **zero AI inference dependency** (`NFR-007`) and enforces unidirectional Spring Modulith boundaries:

- `booking` -> `tenant.api` (`TenantAuthorizationService`, `BranchLookupService`)
- `booking` -> `crm.api` (`CrmMessagingPort`) — reuses existing CRM customers, zero direct CRM repo access
- `booking` -> `shared` (`AuditService`, `TenantContextHolder`, `PageResponse`, web exceptions)
- `messaging` -> `booking.api` (`BookingEvents`) — post-commit listener (`TransactionPhase.AFTER_COMMIT` + `REQUIRES_NEW`) so booking transactions never depend on external WhatsApp availability.

---

## 2. Booking Lifecycle

Supported statuses: `PENDING`, `CONFIRMED`, `COMPLETED`, `CANCELLED`, `NO_SHOW`.

```text
PENDING   --> CONFIRMED | CANCELLED
CONFIRMED --> COMPLETED | CANCELLED | NO_SHOW
COMPLETED, CANCELLED, NO_SHOW --> terminal (no further transitions or reschedules)
```

- Repeated identical status updates are idempotent.
- Invalid transitions return `409 Conflict`.
- Every status change writes an append-only row to `booking_status_history` and an audit event (`BOOKING_STATUS_CHANGED`).
- Every reschedule preserves the previous/new resource and UTC timestamps in `booking_reschedule_history` and emits `BookingRescheduled` with an incrementing sequence number.

---

## 3. Timezone & DST Handling (`SlotGenerator`)

- All appointment timestamps (`start_at`, `end_at`, `resource_time_off.*`) are stored in **UTC (`TIMESTAMPTZ`)**.
- Branch operating hours and weekly staff availability are configured as local `TIME` rules interpreted in the branch's IANA timezone (default `Asia/Kolkata`).
- `SlotGenerator.toSafeUtc` uses `ZonedDateTime.of(date, time, zone).withEarlierOffsetAtOverlap().toInstant()` so:
  - DST spring-forward gaps never generate non-existent local appointment slots.
  - DST fall-back repeated hours never emit duplicate UTC instants.
- Buffer minutes are applied between consecutive slot reservations without extending the persisted customer appointment end time.

---

## 4. Concurrency & Double-Booking Protection (`NFR-003`)

GrowthOS enforces double-booking prevention at **three layers**:

1. **Application pre-check:** Queries `BookingRepository.findOverlappingActive` inside the booking transaction.
2. **PostgreSQL GiST exclusion constraint (`V5__sprint6_services_bookings.sql`):**
   ```sql
   CREATE EXTENSION IF NOT EXISTS btree_gist;
   CONSTRAINT ex_bookings_no_overlap EXCLUDE USING gist (
       tenant_id WITH =,
       resource_id WITH =,
       tstzrange(start_at, end_at, '[)') WITH &&
   ) WHERE (status IN ('PENDING', 'CONFIRMED'))
   ```
   Under simultaneous parallel booking requests, PostgreSQL guarantees **at most one** transaction commits; the losing transaction raises `DataIntegrityViolationException`, translated cleanly to `409 Conflict`.
3. **Idempotency guard:** Partial unique index `uq_bookings_tenant_idempotency` on `(tenant_id, idempotency_key)` ensures retried `POST /bookings` calls return the original booking without duplicate inserts or notifications.

---

## 5. Decoupled WhatsApp Notification Flow

`BookingNotificationListener` subscribes to `BookingEvents` after commit:

- `BookingCreated` (`booking:created:{bookingId}`)
- `BookingConfirmed` (`booking:confirmed:{bookingId}`)
- `BookingCancelled` (`booking:cancelled:{bookingId}`)
- `BookingRescheduled` (`booking:rescheduled:{bookingId}:{seq}`)
- `BookingCompleted` (`booking:completed:{bookingId}`)

Policy safeguards:
- Deduplicates strictly by `messages.idempotency_key`.
- Uses the tenant's active channel (`MOCK_WHATSAPP` locally; no external calls).
- Only sends free-form `TEXT` when an existing conversation is inside the **24-hour customer service window**; outside the window, requires an `APPROVED` `UTILITY` template, otherwise skips and records `BOOKING_NOTIFICATION_SKIPPED`.
- Never initiates unsolicited conversations with customers who have no existing thread.

---

## 6. Authorization Matrix

| Action | Owner / Admin / Manager | Sales / Support Agent | Unauthenticated / Foreign Tenant |
| :--- | :---: | :---: | :---: |
| Create/update/archive categories & services | Allow | `403 Forbidden` | `401` / `403` |
| Configure branch hours, resources, availability, time-off | Allow | `403 Forbidden` | `401` / `403` |
| List services, resources, available slots, bookings | Allow | Allow | `401` / `403` |
| Create, confirm, reschedule, cancel, complete bookings | Allow | Allow | `401` / `403` |
| Cross-tenant customer/resource/service reference | Rejected (`404`) | Rejected (`404`) | `401` / `403` |

---

## 7. Known Limitations & Future AI Readiness

- Multi-capacity group slots (`capacity > 1`) and online payment capture are not included in Sprint 6.
- Unsolicited WhatsApp initiation outside an existing conversation thread is intentionally blocked until Meta-approved utility templates are configured.
- Future Sprint 7 **Booking Agent** will invoke `ServiceCatalogueService`, `ResourceAvailabilityService`, and `BookingService` strictly through policy-checked tools (`NFR-005`) — never directly accessing booking tables.
