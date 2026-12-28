package com.growthos.booking.internal;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class BookingDtos {

    private BookingDtos() {}

    public record ServiceCategoryResponse(
            UUID id, String name, String description, int sortOrder, boolean active, Instant createdAt, Instant archivedAt
    ) {}

    public record BranchAvailabilityView(
            UUID branchId, String branchName, boolean available, Long overridePriceMinorUnits
    ) {}

    public record ServiceResponse(
            UUID id, UUID tenantId, UUID categoryId, String categoryName, String name, String description,
            int durationMinutes, int bufferMinutes, long priceMinorUnits, String currency,
            boolean active, Instant createdAt, Instant updatedAt, Instant archivedAt,
            List<BranchAvailabilityView> branches
    ) {}

    public record BranchHoursResponse(
            UUID id, UUID branchId, int dayOfWeek, LocalTime openTime, LocalTime closeTime, boolean closed
    ) {}

    public record StaffResourceResponse(
            UUID id, UUID tenantId, UUID branchId, String branchName, UUID userId, String name, String roleTitle,
            boolean active, List<UUID> serviceIds, Instant createdAt, Instant archivedAt
    ) {}

    public record ResourceAvailabilityResponse(
            UUID id, UUID resourceId, int dayOfWeek, LocalTime startTime, LocalTime endTime, int slotIntervalMinutes, boolean active
    ) {}

    public record ResourceTimeOffResponse(
            UUID id, UUID resourceId, Instant startAt, Instant endAt, String reason, Instant createdAt
    ) {}

    public record AvailableSlot(
            UUID resourceId, String resourceName, UUID branchId, String branchTimezone,
            LocalDate localDate, Instant startAt, Instant endAt, String localStartTime, String localEndTime,
            long priceMinorUnits, String currency
    ) {}

    public record BookingResponse(
            UUID id, UUID tenantId, String bookingRef,
            UUID branchId, String branchName, String branchTimezone,
            UUID customerId, String customerName, String customerPhone,
            UUID serviceId, String serviceName, int durationMinutes,
            UUID resourceId, String resourceName,
            Instant startAt, Instant endAt,
            String status, long priceMinorUnits, String currency,
            String notes, UUID createdByUserId, Instant createdAt, Instant updatedAt
    ) {}

    public record StatusHistoryResponse(
            UUID id, String previousStatus, String newStatus, UUID actorUserId, String reason, Instant createdAt
    ) {}

    public record RescheduleHistoryResponse(
            UUID id, UUID previousResourceId, UUID newResourceId,
            Instant previousStartAt, Instant previousEndAt, Instant newStartAt, Instant newEndAt,
            UUID actorUserId, String reason, Instant createdAt
    ) {}

    public record CurrencyRevenue(String currency, long amountMinorUnits) {}

    public record BookingSummaryResponse(
            long totalBookings,
            Map<String, Long> countByStatus,
            long pendingBookings,
            long confirmedBookings,
            long completedBookings,
            long cancelledBookings,
            long noShowBookings,
            List<CurrencyRevenue> confirmedRevenueByCurrency
    ) {}
}
