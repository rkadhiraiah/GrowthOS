package com.growthos.booking.internal;

import com.growthos.booking.api.BookingAgentPort;
import com.growthos.identity.api.AuthenticatedUser;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
class DefaultBookingAgentPort implements BookingAgentPort {

    private final ServiceCatalogueService catalogueService;
    private final ResourceAvailabilityService availabilityService;
    private final BookingService bookingService;

    DefaultBookingAgentPort(
            ServiceCatalogueService catalogueService,
            ResourceAvailabilityService availabilityService,
            BookingService bookingService
    ) {
        this.catalogueService = catalogueService;
        this.availabilityService = availabilityService;
        this.bookingService = bookingService;
    }

    @Override
    public List<ServiceSummary> searchServices(AuthenticatedUser actor, UUID tenantId, String query) {
        return catalogueService.listServices(actor, tenantId, query, null, null, false).stream()
                .map(s -> new ServiceSummary(
                        s.id(), s.name(), s.durationMinutes(), s.priceMinorUnits(), s.currency(),
                        s.branches().stream().filter(BookingDtos.BranchAvailabilityView::available)
                                .map(BookingDtos.BranchAvailabilityView::branchId).toList()
                ))
                .toList();
    }

    @Override
    public List<SlotSummary> getAvailableSlots(
            AuthenticatedUser actor, UUID tenantId, UUID branchId, UUID serviceId, LocalDate date, UUID resourceId
    ) {
        return availabilityService.generateAvailableSlots(actor, tenantId, branchId, serviceId, date, resourceId).stream()
                .map(s -> new SlotSummary(
                        s.resourceId(), s.resourceName(), s.branchId(), s.branchTimezone(),
                        s.startAt(), s.endAt(), s.localStartTime(), s.localEndTime(),
                        s.priceMinorUnits(), s.currency()
                ))
                .toList();
    }

    @Override
    public BookingSummary getBookingDetails(AuthenticatedUser actor, UUID tenantId, UUID bookingId) {
        return toSummary(bookingService.getBooking(actor, tenantId, bookingId));
    }

    @Override
    public BookingSummary createBooking(
            AuthenticatedUser actor, UUID tenantId, UUID branchId, UUID customerId,
            UUID serviceId, UUID resourceId, Instant startAt, String notes, String idempotencyKey
    ) {
        return toSummary(bookingService.createBooking(
                actor, tenantId, branchId, customerId, serviceId, resourceId, startAt, notes, idempotencyKey
        ));
    }

    @Override
    public BookingSummary rescheduleBooking(
            AuthenticatedUser actor, UUID tenantId, UUID bookingId, UUID resourceId, Instant newStartAt, String reason
    ) {
        return toSummary(bookingService.rescheduleBooking(actor, tenantId, bookingId, resourceId, newStartAt, reason));
    }

    @Override
    public BookingSummary cancelBooking(AuthenticatedUser actor, UUID tenantId, UUID bookingId, String reason) {
        return toSummary(bookingService.cancelBooking(actor, tenantId, bookingId, reason));
    }

    private BookingSummary toSummary(BookingDtos.BookingResponse b) {
        return new BookingSummary(
                b.id(), b.bookingRef(), b.branchId(), b.customerId(), b.customerName(),
                b.serviceId(), b.serviceName(), b.resourceId(), b.resourceName(),
                b.startAt(), b.endAt(), b.branchTimezone(), b.status(),
                b.priceMinorUnits(), b.currency()
        );
    }
}
