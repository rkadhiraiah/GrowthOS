package com.growthos.booking.internal;

import com.growthos.booking.api.BookingEvents;
import com.growthos.crm.api.CrmMessagingPort;
import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.shared.audit.AuditService;
import com.growthos.shared.tenant.TenantContextHolder;
import com.growthos.shared.web.ConflictException;
import com.growthos.shared.web.PageResponse;
import com.growthos.shared.web.ResourceNotFoundException;
import com.growthos.tenant.api.BranchLookupService;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class BookingService {

    private final BookingRepository bookingRepository;
    private final BookingStatusHistoryRepository statusHistoryRepository;
    private final BookingRescheduleHistoryRepository rescheduleHistoryRepository;
    private final ServiceCatalogueService catalogueService;
    private final ResourceAvailabilityService availabilityService;
    private final BranchLookupService branchLookup;
    private final CrmMessagingPort crmPort;
    private final TenantAuthorizationService tenantAuth;
    private final AuditService auditService;
    private final ApplicationEventPublisher eventPublisher;

    BookingService(
            BookingRepository bookingRepository,
            BookingStatusHistoryRepository statusHistoryRepository,
            BookingRescheduleHistoryRepository rescheduleHistoryRepository,
            ServiceCatalogueService catalogueService,
            ResourceAvailabilityService availabilityService,
            BranchLookupService branchLookup,
            CrmMessagingPort crmPort,
            TenantAuthorizationService tenantAuth,
            AuditService auditService,
            ApplicationEventPublisher eventPublisher
    ) {
        this.bookingRepository = bookingRepository;
        this.statusHistoryRepository = statusHistoryRepository;
        this.rescheduleHistoryRepository = rescheduleHistoryRepository;
        this.catalogueService = catalogueService;
        this.availabilityService = availabilityService;
        this.branchLookup = branchLookup;
        this.crmPort = crmPort;
        this.tenantAuth = tenantAuth;
        this.auditService = auditService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public BookingDtos.BookingResponse createBooking(
            AuthenticatedUser actor,
            UUID tenantId,
            UUID branchId,
            UUID customerId,
            UUID serviceId,
            UUID resourceId,
            Instant startAt,
            String notes,
            String idempotencyKeyRaw
    ) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        TenantContextHolder.setTenantId(tenantId);
        try {
            String idempotencyKey = (idempotencyKeyRaw == null || idempotencyKeyRaw.isBlank()) ? null : idempotencyKeyRaw.trim();
            if (idempotencyKey != null) {
                var existing = bookingRepository.findByTenantIdAndIdempotencyKey(tenantId, idempotencyKey);
                if (existing.isPresent()) {
                    return toResponse(tenantId, existing.get());
                }
            }

            if (startAt == null) {
                throw new IllegalArgumentException("startAt is required.");
            }
            BranchLookupService.BranchInfo branch = branchLookup.findBranch(tenantId, branchId)
                    .orElseThrow(() -> new ResourceNotFoundException("Branch not found in this business."));
            if (!branch.active()) {
                throw new ConflictException("Selected branch is inactive.");
            }
            CrmMessagingPort.CustomerMatch customer = crmPort.findCustomer(tenantId, customerId)
                    .orElseThrow(() -> new ResourceNotFoundException("Customer not found in this business."));
            if ("ARCHIVED".equals(customer.status())) {
                throw new ConflictException("Cannot create booking for an archived customer.");
            }
            ServiceEntity service = catalogueService.requireActiveService(tenantId, serviceId);
            long priceMinor = catalogueService.resolveBranchPrice(tenantId, service, branchId);
            StaffResourceEntity resource = availabilityService.requireActiveResourceInBranch(tenantId, branchId, resourceId);

            Instant endAt = startAt.plus(Duration.ofMinutes(service.getDurationMinutes()));
            availabilityService.validateBookableWindow(tenantId, branch, resource, serviceId, startAt, endAt);

            if (!bookingRepository.findOverlappingActive(tenantId, resourceId, startAt, endAt, null).isEmpty()) {
                throw new ConflictException("The selected resource is already booked for an overlapping time slot.");
            }

            Instant now = Instant.now();
            String bookingRef = "BK-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
            BookingEntity booking = new BookingEntity(
                    UUID.randomUUID(), tenantId, branchId, customerId, serviceId, resourceId,
                    bookingRef, startAt, endAt, BookingStatus.PENDING,
                    priceMinor, service.getCurrency().trim(), blankToNull(notes), idempotencyKey,
                    actor.userId(), now
            );

            try {
                bookingRepository.saveAndFlush(booking);
            } catch (DataAccessException | jakarta.persistence.PersistenceException ex) {
                if (idempotencyKey != null && hasCauseContaining(ex, "uq_bookings_tenant_idempotency")) {
                    var winner = bookingRepository.findByTenantIdAndIdempotencyKey(tenantId, idempotencyKey);
                    if (winner.isPresent()) {
                        return toResponse(tenantId, winner.get());
                    }
                }
                if (isOverlapOrUniqueViolation(ex)) {
                    throw new ConflictException("The selected resource is already booked for an overlapping time slot.");
                }
                throw ex;
            }

            statusHistoryRepository.save(new BookingStatusHistoryEntity(
                    UUID.randomUUID(), tenantId, booking.getId(), null, BookingStatus.PENDING.name(),
                    actor.userId(), "Booking created", now
            ));

            auditService.record(tenantId, "USER", actor.userId().toString(), "BOOKING_CREATED",
                    "BOOKING", booking.getId().toString(),
                    Map.of("bookingRef", bookingRef, "serviceId", serviceId.toString(), "resourceId", resourceId.toString()));

            eventPublisher.publishEvent(new BookingEvents.BookingCreated(
                    tenantId, booking.getId(), bookingRef, branchId, customerId, serviceId, service.getName(),
                    resourceId, resource.getName(), startAt, endAt, branch.timezone(), priceMinor, service.getCurrency().trim(), now
            ));

            return toResponse(tenantId, booking);
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional
    public BookingDtos.BookingResponse updateStatus(
            AuthenticatedUser actor, UUID tenantId, UUID bookingId, String targetStatusRaw, String reason
    ) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        BookingStatus target;
        try {
            target = BookingStatus.valueOf(targetStatusRaw.trim().toUpperCase(Locale.ROOT));
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid booking status: " + targetStatusRaw);
        }

        BookingEntity booking = bookingRepository.findByTenantIdAndId(tenantId, bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found."));

        // Idempotent repeat status update.
        if (booking.getStatus() == target) {
            return toResponse(tenantId, booking);
        }
        if (!booking.getStatus().canTransitionTo(target)) {
            throw new ConflictException("Invalid booking status transition from " + booking.getStatus() + " to " + target + ".");
        }

        BookingStatus previous = booking.getStatus();
        Instant now = Instant.now();
        booking.updateStatus(target, now);
        bookingRepository.save(booking);

        statusHistoryRepository.save(new BookingStatusHistoryEntity(
                UUID.randomUUID(), tenantId, booking.getId(), previous.name(), target.name(),
                actor.userId(), blankToNull(reason), now
        ));

        auditService.record(tenantId, "USER", actor.userId().toString(), "BOOKING_STATUS_CHANGED",
                "BOOKING", booking.getId().toString(),
                Map.of("previousStatus", previous.name(), "newStatus", target.name()));

        BranchLookupService.BranchInfo branch = branchLookup.findBranch(tenantId, booking.getBranchId()).orElse(null);
        ServiceEntity service = catalogueService.requireActiveServiceSafe(tenantId, booking.getServiceId());
        String tz = branch == null ? "UTC" : branch.timezone();
        String svcName = service == null ? "Appointment" : service.getName();

        switch (target) {
            case CONFIRMED -> eventPublisher.publishEvent(new BookingEvents.BookingConfirmed(
                    tenantId, booking.getId(), booking.getBookingRef(), booking.getCustomerId(), svcName, booking.getStartAt(), tz, now
            ));
            case CANCELLED -> eventPublisher.publishEvent(new BookingEvents.BookingCancelled(
                    tenantId, booking.getId(), booking.getBookingRef(), booking.getCustomerId(), svcName, booking.getStartAt(), tz, blankToNull(reason), now
            ));
            case COMPLETED -> eventPublisher.publishEvent(new BookingEvents.BookingCompleted(
                    tenantId, booking.getId(), booking.getBookingRef(), booking.getCustomerId(), svcName, booking.getStartAt(), tz, now
            ));
            default -> { /* NO_SHOW does not emit customer confirmation message */ }
        }

        return toResponse(tenantId, booking);
    }

    @Transactional
    public BookingDtos.BookingResponse cancelBooking(AuthenticatedUser actor, UUID tenantId, UUID bookingId, String reason) {
        return updateStatus(actor, tenantId, bookingId, BookingStatus.CANCELLED.name(), reason);
    }

    @Transactional
    public BookingDtos.BookingResponse rescheduleBooking(
            AuthenticatedUser actor, UUID tenantId, UUID bookingId, UUID newResourceId, Instant newStartAt, String reason
    ) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        BookingEntity booking = bookingRepository.findByTenantIdAndId(tenantId, bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found."));
        if (booking.getStatus().isTerminal()) {
            throw new ConflictException("Terminal bookings (" + booking.getStatus() + ") cannot be rescheduled.");
        }
        if (newStartAt == null) {
            throw new IllegalArgumentException("newStartAt is required.");
        }

        UUID targetResourceId = newResourceId == null ? booking.getResourceId() : newResourceId;
        BranchLookupService.BranchInfo branch = branchLookup.findBranch(tenantId, booking.getBranchId())
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found."));
        ServiceEntity service = catalogueService.requireActiveService(tenantId, booking.getServiceId());
        StaffResourceEntity resource = availabilityService.requireActiveResourceInBranch(tenantId, booking.getBranchId(), targetResourceId);

        Instant newEndAt = newStartAt.plus(Duration.ofMinutes(service.getDurationMinutes()));
        availabilityService.validateBookableWindow(tenantId, branch, resource, service.getId(), newStartAt, newEndAt);

        if (!bookingRepository.findOverlappingActive(tenantId, targetResourceId, newStartAt, newEndAt, booking.getId()).isEmpty()) {
            throw new ConflictException("The selected resource is already booked for an overlapping time slot.");
        }

        UUID prevResource = booking.getResourceId();
        Instant prevStart = booking.getStartAt();
        Instant prevEnd = booking.getEndAt();
        Instant now = Instant.now();

        booking.reschedule(targetResourceId, newStartAt, newEndAt, now);
        try {
            bookingRepository.saveAndFlush(booking);
        } catch (DataAccessException | jakarta.persistence.PersistenceException ex) {
            if (isOverlapOrUniqueViolation(ex)) {
                throw new ConflictException("The selected resource is already booked for an overlapping time slot.");
            }
            throw ex;
        }

        rescheduleHistoryRepository.save(new BookingRescheduleHistoryEntity(
                UUID.randomUUID(), tenantId, booking.getId(), prevResource, targetResourceId,
                prevStart, prevEnd, newStartAt, newEndAt, actor.userId(), blankToNull(reason), now
        ));
        int seq = (int) rescheduleHistoryRepository.countByTenantIdAndBookingId(tenantId, booking.getId());

        auditService.record(tenantId, "USER", actor.userId().toString(), "BOOKING_RESCHEDULED",
                "BOOKING", booking.getId().toString(),
                Map.of("previousStartAt", prevStart.toString(), "newStartAt", newStartAt.toString()));

        eventPublisher.publishEvent(new BookingEvents.BookingRescheduled(
                tenantId, booking.getId(), booking.getBookingRef(), booking.getCustomerId(),
                service.getName(), prevStart, newStartAt, branch.timezone(), seq, now
        ));

        return toResponse(tenantId, booking);
    }

    @Transactional(readOnly = true)
    public BookingDtos.BookingResponse getBooking(AuthenticatedUser actor, UUID tenantId, UUID bookingId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        BookingEntity booking = bookingRepository.findByTenantIdAndId(tenantId, bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found."));
        return toResponse(tenantId, booking);
    }

    @Transactional(readOnly = true)
    public PageResponse<BookingDtos.BookingResponse> listBookings(
            AuthenticatedUser actor, UUID tenantId, UUID branchId, UUID resourceId,
            String statusRaw, Instant fromAt, Instant toAt, int page, int size
    ) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        BookingStatus status = (statusRaw == null || statusRaw.isBlank()) ? null
                : BookingStatus.valueOf(statusRaw.trim().toUpperCase(Locale.ROOT));
        org.springframework.data.jpa.domain.Specification<BookingEntity> spec = (root, query, cb) -> {
            java.util.List<jakarta.persistence.criteria.Predicate> preds = new java.util.ArrayList<>();
            preds.add(cb.equal(root.get("tenantId"), tenantId));
            if (branchId != null) preds.add(cb.equal(root.get("branchId"), branchId));
            if (resourceId != null) preds.add(cb.equal(root.get("resourceId"), resourceId));
            if (status != null) preds.add(cb.equal(root.get("status"), status));
            if (fromAt != null) preds.add(cb.greaterThanOrEqualTo(root.get("startAt"), fromAt));
            if (toAt != null) preds.add(cb.lessThan(root.get("startAt"), toAt));
            return cb.and(preds.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        Page<BookingEntity> res = bookingRepository.findAll(
                spec,
                PageRequest.of(PageResponse.clampPage(page), PageResponse.clampSize(size),
                        org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.ASC, "startAt"))
        );
        return new PageResponse<>(
                res.getContent().stream().map(b -> toResponse(tenantId, b)).toList(),
                res.getNumber(), res.getSize(), res.getTotalElements(), res.getTotalPages()
        );
    }

    @Transactional(readOnly = true)
    public List<BookingDtos.StatusHistoryResponse> getStatusHistory(AuthenticatedUser actor, UUID tenantId, UUID bookingId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        bookingRepository.findByTenantIdAndId(tenantId, bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found."));
        return statusHistoryRepository.findByTenantIdAndBookingIdOrderByCreatedAtAsc(tenantId, bookingId).stream()
                .map(h -> new BookingDtos.StatusHistoryResponse(
                        h.getId(), h.getPreviousStatus(), h.getNewStatus(), h.getActorUserId(), h.getReason(), h.getCreatedAt()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<BookingDtos.RescheduleHistoryResponse> getRescheduleHistory(AuthenticatedUser actor, UUID tenantId, UUID bookingId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        bookingRepository.findByTenantIdAndId(tenantId, bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found."));
        return rescheduleHistoryRepository.findByTenantIdAndBookingIdOrderByCreatedAtAsc(tenantId, bookingId).stream()
                .map(h -> new BookingDtos.RescheduleHistoryResponse(
                        h.getId(), h.getPreviousResourceId(), h.getNewResourceId(),
                        h.getPreviousStartAt(), h.getPreviousEndAt(), h.getNewStartAt(), h.getNewEndAt(),
                        h.getActorUserId(), h.getReason(), h.getCreatedAt()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public BookingDtos.BookingSummaryResponse summarize(AuthenticatedUser actor, UUID tenantId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        Map<String, Long> byStatus = new LinkedHashMap<>();
        long pending = bookingRepository.countByTenantIdAndStatus(tenantId, BookingStatus.PENDING);
        long confirmed = bookingRepository.countByTenantIdAndStatus(tenantId, BookingStatus.CONFIRMED);
        long completed = bookingRepository.countByTenantIdAndStatus(tenantId, BookingStatus.COMPLETED);
        long cancelled = bookingRepository.countByTenantIdAndStatus(tenantId, BookingStatus.CANCELLED);
        long noShow = bookingRepository.countByTenantIdAndStatus(tenantId, BookingStatus.NO_SHOW);
        byStatus.put("PENDING", pending);
        byStatus.put("CONFIRMED", confirmed);
        byStatus.put("COMPLETED", completed);
        byStatus.put("CANCELLED", cancelled);
        byStatus.put("NO_SHOW", noShow);

        List<BookingDtos.CurrencyRevenue> rev = bookingRepository.sumConfirmedRevenueByCurrency(tenantId).stream()
                .map(row -> new BookingDtos.CurrencyRevenue(row[0].toString().trim(), ((Number) row[1]).longValue()))
                .toList();

        return new BookingDtos.BookingSummaryResponse(
                bookingRepository.countByTenantId(tenantId), byStatus,
                pending, confirmed, completed, cancelled, noShow, rev
        );
    }

    private BookingDtos.BookingResponse toResponse(UUID tenantId, BookingEntity b) {
        BranchLookupService.BranchInfo branch = branchLookup.findBranch(tenantId, b.getBranchId()).orElse(null);
        CrmMessagingPort.CustomerMatch cust = crmPort.findCustomer(tenantId, b.getCustomerId()).orElse(null);
        ServiceEntity svc = catalogueService.requireActiveServiceSafe(tenantId, b.getServiceId());
        StaffResourceEntity res = availabilityService.findResourceSafe(tenantId, b.getResourceId());
        return new BookingDtos.BookingResponse(
                b.getId(), b.getTenantId(), b.getBookingRef(),
                b.getBranchId(), branch == null ? "Branch" : branch.name(), branch == null ? "UTC" : branch.timezone(),
                b.getCustomerId(), cust == null ? "Customer" : cust.fullName(), cust == null ? null : cust.phone(),
                b.getServiceId(), svc == null ? "Service" : svc.getName(), svc == null ? 0 : svc.getDurationMinutes(),
                b.getResourceId(), res == null ? "Resource" : res.getName(),
                b.getStartAt(), b.getEndAt(), b.getStatus().name(),
                b.getPriceMinorUnits(), b.getCurrency().trim(), b.getNotes(),
                b.getCreatedByUserId(), b.getCreatedAt(), b.getUpdatedAt()
        );
    }

    private boolean isOverlapOrUniqueViolation(Throwable ex) {
        return hasCauseContaining(ex, "ex_bookings_no_overlap")
                || hasCauseContaining(ex, "uq_bookings_tenant_idempotency")
                || hasCauseContaining(ex, "23P01")
                || hasCauseContaining(ex, "conflicting key value violates exclusion constraint");
    }

    private boolean hasCauseContaining(Throwable ex, String token) {
        Throwable cur = ex;
        while (cur != null) {
            String msg = cur.getMessage();
            if (msg != null && msg.contains(token)) {
                return true;
            }
            if (cur instanceof java.sql.SQLException sqlEx && token.equals(sqlEx.getSQLState())) {
                return true;
            }
            cur = cur.getCause();
        }
        return false;
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
