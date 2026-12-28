package com.growthos.booking.api;

import java.time.Instant;
import java.util.UUID;

/**
 * Domain events published by the Booking Engine for decoupled Messaging notifications,
 * Analytics, and future Agentic AI subscribers (NFR-007).
 */
public final class BookingEvents {

    private BookingEvents() {
    }

    public record BookingCreated(
            UUID tenantId, UUID bookingId, String bookingRef, UUID branchId,
            UUID customerId, UUID serviceId, String serviceName, UUID resourceId,
            String resourceName, Instant startAt, Instant endAt, String branchTimezone,
            long priceMinorUnits, String currency, Instant occurredAt
    ) {}

    public record BookingConfirmed(
            UUID tenantId, UUID bookingId, String bookingRef, UUID customerId,
            String serviceName, Instant startAt, String branchTimezone, Instant occurredAt
    ) {}

    public record BookingCancelled(
            UUID tenantId, UUID bookingId, String bookingRef, UUID customerId,
            String serviceName, Instant startAt, String branchTimezone, String reason, Instant occurredAt
    ) {}

    public record BookingRescheduled(
            UUID tenantId, UUID bookingId, String bookingRef, UUID customerId,
            String serviceName, Instant previousStartAt, Instant newStartAt,
            String branchTimezone, int rescheduleSequence, Instant occurredAt
    ) {}

    public record BookingCompleted(
            UUID tenantId, UUID bookingId, String bookingRef, UUID customerId,
            String serviceName, Instant startAt, String branchTimezone, Instant occurredAt
    ) {}
}
