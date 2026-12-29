package com.growthos.booking.api;

import com.growthos.identity.api.AuthenticatedUser;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Controlled business port exposed to Agentic AI tools via Spring Modulith NamedInterface("api").
 * Agents never access booking repositories or tables directly (NFR-005).
 */
public interface BookingAgentPort {

    List<ServiceSummary> searchServices(AuthenticatedUser actor, UUID tenantId, String query);

    List<SlotSummary> getAvailableSlots(
            AuthenticatedUser actor, UUID tenantId, UUID branchId, UUID serviceId, LocalDate date, UUID resourceId
    );

    BookingSummary getBookingDetails(AuthenticatedUser actor, UUID tenantId, UUID bookingId);

    BookingSummary createBooking(
            AuthenticatedUser actor,
            UUID tenantId,
            UUID branchId,
            UUID customerId,
            UUID serviceId,
            UUID resourceId,
            Instant startAt,
            String notes,
            String idempotencyKey
    );

    BookingSummary rescheduleBooking(
            AuthenticatedUser actor, UUID tenantId, UUID bookingId, UUID resourceId, Instant newStartAt, String reason
    );

    BookingSummary cancelBooking(AuthenticatedUser actor, UUID tenantId, UUID bookingId, String reason);

    record ServiceSummary(
            UUID id, String name, int durationMinutes, long priceMinorUnits, String currency, List<UUID> branchIds
    ) {}

    record SlotSummary(
            UUID resourceId, String resourceName, UUID branchId, String branchTimezone,
            Instant startAt, Instant endAt, String localStartTime, String localEndTime,
            long priceMinorUnits, String currency
    ) {}

    record BookingSummary(
            UUID id, String bookingRef, UUID branchId, UUID customerId, String customerName,
            UUID serviceId, String serviceName, UUID resourceId, String resourceName,
            Instant startAt, Instant endAt, String branchTimezone, String status,
            long priceMinorUnits, String currency
    ) {}
}
