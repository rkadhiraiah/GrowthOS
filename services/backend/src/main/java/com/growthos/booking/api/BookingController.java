package com.growthos.booking.api;

import com.growthos.booking.internal.BookingDtos;
import com.growthos.booking.internal.BookingService;
import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.shared.web.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/bookings")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping
    public ResponseEntity<BookingDtos.BookingResponse> create(
            Authentication auth,
            @PathVariable UUID tenantId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateBookingRequest request
    ) {
        BookingDtos.BookingResponse created = bookingService.createBooking(
                currentUser(auth), tenantId, request.branchId(), request.customerId(),
                request.serviceId(), request.resourceId(), request.startAt(),
                request.notes(), idempotencyKey
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    public PageResponse<BookingDtos.BookingResponse> list(
            Authentication auth,
            @PathVariable UUID tenantId,
            @RequestParam(required = false) UUID branchId,
            @RequestParam(required = false) UUID resourceId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Instant fromAt,
            @RequestParam(required = false) Instant toAt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return bookingService.listBookings(currentUser(auth), tenantId, branchId, resourceId, status, fromAt, toAt, page, size);
    }

    @GetMapping("/summary")
    public BookingDtos.BookingSummaryResponse summary(Authentication auth, @PathVariable UUID tenantId) {
        return bookingService.summarize(currentUser(auth), tenantId);
    }

    @GetMapping("/{bookingId}")
    public BookingDtos.BookingResponse get(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID bookingId
    ) {
        return bookingService.getBooking(currentUser(auth), tenantId, bookingId);
    }

    @PatchMapping("/{bookingId}/status")
    public BookingDtos.BookingResponse updateStatus(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID bookingId,
            @Valid @RequestBody StatusRequest request
    ) {
        return bookingService.updateStatus(currentUser(auth), tenantId, bookingId, request.status(), request.reason());
    }

    @PostMapping("/{bookingId}/reschedule")
    public BookingDtos.BookingResponse reschedule(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID bookingId,
            @Valid @RequestBody RescheduleRequest request
    ) {
        return bookingService.rescheduleBooking(
                currentUser(auth), tenantId, bookingId, request.resourceId(), request.newStartAt(), request.reason()
        );
    }

    @PostMapping("/{bookingId}/cancel")
    public BookingDtos.BookingResponse cancel(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID bookingId,
            @RequestBody(required = false) ReasonRequest request
    ) {
        return bookingService.cancelBooking(
                currentUser(auth), tenantId, bookingId, request == null ? null : request.reason()
        );
    }

    @GetMapping("/{bookingId}/history")
    public List<BookingDtos.StatusHistoryResponse> statusHistory(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID bookingId
    ) {
        return bookingService.getStatusHistory(currentUser(auth), tenantId, bookingId);
    }

    @GetMapping("/{bookingId}/reschedules")
    public List<BookingDtos.RescheduleHistoryResponse> rescheduleHistory(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID bookingId
    ) {
        return bookingService.getRescheduleHistory(currentUser(auth), tenantId, bookingId);
    }

    private AuthenticatedUser currentUser(Authentication auth) {
        return (AuthenticatedUser) auth.getPrincipal();
    }

    public record CreateBookingRequest(
            @NotNull UUID branchId,
            @NotNull UUID customerId,
            @NotNull UUID serviceId,
            @NotNull UUID resourceId,
            @NotNull Instant startAt,
            @Size(max = 500) String notes
    ) {}

    public record StatusRequest(
            @NotBlank String status,
            @Size(max = 300) String reason
    ) {}

    public record RescheduleRequest(
            UUID resourceId,
            @NotNull Instant newStartAt,
            @Size(max = 300) String reason
    ) {}

    public record ReasonRequest(@Size(max = 300) String reason) {}
}
