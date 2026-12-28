package com.growthos.booking.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.shared.audit.AuditService;
import com.growthos.shared.web.ConflictException;
import com.growthos.shared.web.ResourceNotFoundException;
import com.growthos.tenant.api.BranchLookupService;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ResourceAvailabilityService {

    private final StaffResourceRepository resourceRepository;
    private final ResourceServiceRepository resourceServiceRepository;
    private final ResourceAvailabilityRepository availabilityRepository;
    private final ResourceTimeOffRepository timeOffRepository;
    private final BranchOperatingHoursRepository branchHoursRepository;
    private final BookingRepository bookingRepository;
    private final ServiceCatalogueService catalogueService;
    private final BranchLookupService branchLookup;
    private final TenantAuthorizationService tenantAuth;
    private final AuditService auditService;

    ResourceAvailabilityService(
            StaffResourceRepository resourceRepository,
            ResourceServiceRepository resourceServiceRepository,
            ResourceAvailabilityRepository availabilityRepository,
            ResourceTimeOffRepository timeOffRepository,
            BranchOperatingHoursRepository branchHoursRepository,
            BookingRepository bookingRepository,
            ServiceCatalogueService catalogueService,
            BranchLookupService branchLookup,
            TenantAuthorizationService tenantAuth,
            AuditService auditService
    ) {
        this.resourceRepository = resourceRepository;
        this.resourceServiceRepository = resourceServiceRepository;
        this.availabilityRepository = availabilityRepository;
        this.timeOffRepository = timeOffRepository;
        this.branchHoursRepository = branchHoursRepository;
        this.bookingRepository = bookingRepository;
        this.catalogueService = catalogueService;
        this.branchLookup = branchLookup;
        this.tenantAuth = tenantAuth;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<BookingDtos.BranchHoursResponse> getBranchHours(AuthenticatedUser actor, UUID tenantId, UUID branchId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        branchLookup.findBranch(tenantId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found in this business."));
        return branchHoursRepository.findByTenantIdAndBranchIdOrderByDayOfWeekAsc(tenantId, branchId).stream()
                .map(h -> new BookingDtos.BranchHoursResponse(h.getId(), h.getBranchId(), h.getDayOfWeek(), h.getOpenTime(), h.getCloseTime(), h.isClosed()))
                .toList();
    }

    @Transactional
    public List<BookingDtos.BranchHoursResponse> upsertBranchHours(
            AuthenticatedUser actor, UUID tenantId, UUID branchId, List<BranchHoursInput> entries
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        branchLookup.findBranch(tenantId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found in this business."));
        Instant now = Instant.now();
        for (BranchHoursInput entry : entries) {
            if (entry.dayOfWeek() < 1 || entry.dayOfWeek() > 7) {
                throw new IllegalArgumentException("dayOfWeek must be between 1 (Monday) and 7 (Sunday).");
            }
            if (!entry.closed() && !entry.closeTime().isAfter(entry.openTime())) {
                throw new IllegalArgumentException("Branch closeTime must be after openTime.");
            }
            BranchOperatingHoursEntity entity = branchHoursRepository
                    .findByTenantIdAndBranchIdAndDayOfWeek(tenantId, branchId, (short) entry.dayOfWeek())
                    .orElse(null);
            if (entity == null) {
                entity = new BranchOperatingHoursEntity(
                        UUID.randomUUID(), tenantId, branchId, (short) entry.dayOfWeek(),
                        entry.openTime(), entry.closeTime(), entry.closed(), now
                );
            } else {
                entity.update(entry.openTime(), entry.closeTime(), entry.closed(), now);
            }
            branchHoursRepository.save(entity);
        }
        auditService.record(tenantId, "USER", actor.userId().toString(), "BRANCH_HOURS_UPDATED",
                "BRANCH", branchId.toString(), Map.of("daysUpdated", entries.size()));
        return getBranchHours(actor, tenantId, branchId);
    }

    @Transactional(readOnly = true)
    public List<BookingDtos.StaffResourceResponse> listResources(AuthenticatedUser actor, UUID tenantId, UUID branchId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        Map<UUID, String> branchNames = branchLookup.listBranches(tenantId).stream()
                .collect(Collectors.toMap(BranchLookupService.BranchInfo::id, BranchLookupService.BranchInfo::name));
        List<StaffResourceEntity> list = branchId == null
                ? resourceRepository.findByTenantIdOrderByNameAsc(tenantId)
                : resourceRepository.findByTenantIdAndBranchIdAndActiveTrueOrderByNameAsc(tenantId, branchId);
        return list.stream().map(r -> toResourceResponse(tenantId, r, branchNames)).toList();
    }

    @Transactional
    public BookingDtos.StaffResourceResponse createResource(
            AuthenticatedUser actor, UUID tenantId, UUID branchId, UUID userId, String name, String roleTitle, List<UUID> serviceIds
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        BranchLookupService.BranchInfo branch = branchLookup.findBranch(tenantId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found in this business."));
        if (userId != null) {
            tenantAuth.requireActiveAssignee(tenantId, actor.userId(), userId);
        }
        Instant now = Instant.now();
        StaffResourceEntity entity = new StaffResourceEntity(
                UUID.randomUUID(), tenantId, branchId, userId, name.trim(), blankToNull(roleTitle), now
        );
        resourceRepository.save(entity);

        if (serviceIds != null && !serviceIds.isEmpty()) {
            for (UUID sid : serviceIds) {
                catalogueService.requireActiveService(tenantId, sid);
                resourceServiceRepository.save(new ResourceServiceEntity(tenantId, entity.getId(), sid, now));
            }
        }

        auditService.record(tenantId, "USER", actor.userId().toString(), "RESOURCE_CREATED",
                "STAFF_RESOURCE", entity.getId().toString(), Map.of("name", entity.getName(), "branchId", branchId.toString()));

        return toResourceResponse(tenantId, entity, Map.of(branchId, branch.name()));
    }

    @Transactional
    public BookingDtos.StaffResourceResponse replaceResourceServices(
            AuthenticatedUser actor, UUID tenantId, UUID resourceId, List<UUID> serviceIds
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        StaffResourceEntity resource = requireResource(tenantId, resourceId);
        resourceServiceRepository.deleteByTenantIdAndResourceId(tenantId, resourceId);
        Instant now = Instant.now();
        if (serviceIds != null) {
            for (UUID sid : serviceIds) {
                catalogueService.requireActiveService(tenantId, sid);
                resourceServiceRepository.save(new ResourceServiceEntity(tenantId, resourceId, sid, now));
            }
        }
        auditService.record(tenantId, "USER", actor.userId().toString(), "RESOURCE_SERVICES_UPDATED",
                "STAFF_RESOURCE", resourceId.toString(), Map.of("serviceCount", serviceIds == null ? 0 : serviceIds.size()));
        Map<UUID, String> branchNames = branchLookup.listBranches(tenantId).stream()
                .collect(Collectors.toMap(BranchLookupService.BranchInfo::id, BranchLookupService.BranchInfo::name));
        return toResourceResponse(tenantId, resource, branchNames);
    }

    @Transactional(readOnly = true)
    public List<BookingDtos.ResourceAvailabilityResponse> getResourceAvailability(AuthenticatedUser actor, UUID tenantId, UUID resourceId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        requireResource(tenantId, resourceId);
        return availabilityRepository.findByTenantIdAndResourceIdAndActiveTrueOrderByDayOfWeekAscStartTimeAsc(tenantId, resourceId).stream()
                .map(a -> new BookingDtos.ResourceAvailabilityResponse(
                        a.getId(), a.getResourceId(), a.getDayOfWeek(), a.getStartTime(), a.getEndTime(), a.getSlotIntervalMinutes(), a.isActive()
                ))
                .toList();
    }

    @Transactional
    public List<BookingDtos.ResourceAvailabilityResponse> replaceResourceAvailability(
            AuthenticatedUser actor, UUID tenantId, UUID resourceId, List<AvailabilityWindowInput> windows
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        requireResource(tenantId, resourceId);
        availabilityRepository.deleteByTenantIdAndResourceId(tenantId, resourceId);
        Instant now = Instant.now();
        for (AvailabilityWindowInput win : windows) {
            if (win.dayOfWeek() < 1 || win.dayOfWeek() > 7) {
                throw new IllegalArgumentException("dayOfWeek must be between 1 and 7.");
            }
            if (!win.endTime().isAfter(win.startTime())) {
                throw new IllegalArgumentException("Availability endTime must be after startTime.");
            }
            int interval = win.slotIntervalMinutes() == null ? 30 : win.slotIntervalMinutes();
            if (interval < 5 || interval > 240) {
                throw new IllegalArgumentException("slotIntervalMinutes must be between 5 and 240.");
            }
            availabilityRepository.save(new ResourceAvailabilityEntity(
                    UUID.randomUUID(), tenantId, resourceId, (short) win.dayOfWeek(), win.startTime(), win.endTime(), interval, now
            ));
        }
        auditService.record(tenantId, "USER", actor.userId().toString(), "RESOURCE_AVAILABILITY_UPDATED",
                "STAFF_RESOURCE", resourceId.toString(), Map.of("windowCount", windows.size()));
        return getResourceAvailability(actor, tenantId, resourceId);
    }

    @Transactional(readOnly = true)
    public List<BookingDtos.ResourceTimeOffResponse> listTimeOff(AuthenticatedUser actor, UUID tenantId, UUID resourceId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        requireResource(tenantId, resourceId);
        return timeOffRepository.findByTenantIdAndResourceIdOrderByStartAtAsc(tenantId, resourceId).stream()
                .map(t -> new BookingDtos.ResourceTimeOffResponse(t.getId(), t.getResourceId(), t.getStartAt(), t.getEndAt(), t.getReason(), t.getCreatedAt()))
                .toList();
    }

    @Transactional
    public BookingDtos.ResourceTimeOffResponse addTimeOff(
            AuthenticatedUser actor, UUID tenantId, UUID resourceId, Instant startAt, Instant endAt, String reason
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        requireResource(tenantId, resourceId);
        if (startAt == null || endAt == null || !endAt.isAfter(startAt)) {
            throw new IllegalArgumentException("Time-off endAt must be after startAt.");
        }
        ResourceTimeOffEntity entity = new ResourceTimeOffEntity(
                UUID.randomUUID(), tenantId, resourceId, startAt, endAt, blankToNull(reason), actor.userId(), Instant.now()
        );
        timeOffRepository.save(entity);
        auditService.record(tenantId, "USER", actor.userId().toString(), "RESOURCE_TIME_OFF_ADDED",
                "STAFF_RESOURCE", resourceId.toString(), Map.of("startAt", startAt.toString(), "endAt", endAt.toString()));
        return new BookingDtos.ResourceTimeOffResponse(entity.getId(), entity.getResourceId(), entity.getStartAt(), entity.getEndAt(), entity.getReason(), entity.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public List<BookingDtos.AvailableSlot> generateAvailableSlots(
            AuthenticatedUser actor, UUID tenantId, UUID branchId, UUID serviceId, LocalDate date, UUID resourceIdFilter
    ) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        if (date == null) {
            throw new IllegalArgumentException("date is required.");
        }
        BranchLookupService.BranchInfo branch = branchLookup.findBranch(tenantId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found in this business."));
        if (!branch.active()) {
            throw new ConflictException("Selected branch is inactive.");
        }
        ServiceEntity service = catalogueService.requireActiveService(tenantId, serviceId);
        long resolvedPrice = catalogueService.resolveBranchPrice(tenantId, service, branchId);
        ZoneId branchZone = ZoneId.of(branch.timezone());
        short dow = (short) date.getDayOfWeek().getValue();

        BranchOperatingHoursEntity branchHours = branchHoursRepository
                .findByTenantIdAndBranchIdAndDayOfWeek(tenantId, branchId, dow)
                .orElse(null);
        if (branchHours != null && branchHours.isClosed()) {
            return List.of();
        }
        LocalTime openTime = branchHours == null ? LocalTime.of(9, 0) : branchHours.getOpenTime();
        LocalTime closeTime = branchHours == null ? LocalTime.of(18, 0) : branchHours.getCloseTime();

        Instant dayStartUtc = date.atStartOfDay(branchZone).toInstant();
        Instant dayEndUtc = date.plusDays(1).atStartOfDay(branchZone).toInstant();

        List<StaffResourceEntity> candidates = resourceIdFilter != null
                ? List.of(requireActiveResourceInBranch(tenantId, branchId, resourceIdFilter))
                : resourceRepository.findByTenantIdAndBranchIdAndActiveTrueOrderByNameAsc(tenantId, branchId);

        List<BookingDtos.AvailableSlot> allSlots = new ArrayList<>();
        for (StaffResourceEntity res : candidates) {
            if (!isResourceEligibleForService(tenantId, res.getId(), serviceId)) {
                continue;
            }
            List<ResourceAvailabilityEntity> windows = availabilityRepository
                    .findByTenantIdAndResourceIdAndDayOfWeekAndActiveTrueOrderByStartTimeAsc(tenantId, res.getId(), dow);
            if (windows.isEmpty()) {
                continue;
            }
            List<SlotGenerator.TimeWindow> blocked = new ArrayList<>();
            timeOffRepository.findOverlapping(tenantId, res.getId(), dayStartUtc, dayEndUtc)
                    .forEach(to -> blocked.add(new SlotGenerator.TimeWindow(to.getStartAt(), to.getEndAt())));
            bookingRepository.findOverlappingActive(tenantId, res.getId(), dayStartUtc, dayEndUtc, null)
                    .forEach(bk -> blocked.add(new SlotGenerator.TimeWindow(bk.getStartAt(), bk.getEndAt())));

            allSlots.addAll(SlotGenerator.generateForDay(
                    res.getId(), res.getName(), branchId, branchZone, date,
                    service.getDurationMinutes(), service.getBufferMinutes(),
                    resolvedPrice, service.getCurrency().trim(),
                    openTime, closeTime, windows, blocked, null
            ));
        }

        allSlots.sort(Comparator.comparing(BookingDtos.AvailableSlot::startAt)
                .thenComparing(BookingDtos.AvailableSlot::resourceName));
        return allSlots;
    }

    /**
     * Validates that a concrete booking interval [startAt, endAt) honors branch operating hours,
     * resource eligibility, resource availability schedule, and resource time-off.
     */
    void validateBookableWindow(
            UUID tenantId, BranchLookupService.BranchInfo branch, StaffResourceEntity resource,
            UUID serviceId, Instant startAt, Instant endAt
    ) {
        if (!isResourceEligibleForService(tenantId, resource.getId(), serviceId)) {
            throw new ConflictException("Selected resource is not eligible to perform this service.");
        }
        ZoneId zone = ZoneId.of(branch.timezone());
        ZonedDateTime localStart = startAt.atZone(zone);
        ZonedDateTime localEnd = endAt.atZone(zone);
        if (!localStart.toLocalDate().equals(localEnd.toLocalDate())) {
            throw new ConflictException("Appointments must start and end on the same business day.");
        }
        short dow = (short) localStart.getDayOfWeek().getValue();
        LocalTime startTime = localStart.toLocalTime();
        LocalTime endTime = localEnd.toLocalTime();

        BranchOperatingHoursEntity branchHours = branchHoursRepository
                .findByTenantIdAndBranchIdAndDayOfWeek(tenantId, branch.id(), dow)
                .orElse(null);
        if (branchHours != null) {
            if (branchHours.isClosed()) {
                throw new ConflictException("Branch is closed on the selected day.");
            }
            if (startTime.isBefore(branchHours.getOpenTime()) || endTime.isAfter(branchHours.getCloseTime())) {
                throw new ConflictException("Requested slot is outside branch operating hours.");
            }
        }

        List<ResourceAvailabilityEntity> windows = availabilityRepository
                .findByTenantIdAndResourceIdAndDayOfWeekAndActiveTrueOrderByStartTimeAsc(tenantId, resource.getId(), dow);
        if (!windows.isEmpty()) {
            boolean fits = windows.stream()
                    .anyMatch(w -> !startTime.isBefore(w.getStartTime()) && !endTime.isAfter(w.getEndTime()));
            if (!fits) {
                throw new ConflictException("Requested slot is outside resource availability hours.");
            }
        }

        if (!timeOffRepository.findOverlapping(tenantId, resource.getId(), startAt, endAt).isEmpty()) {
            throw new ConflictException("Resource is unavailable due to scheduled time off.");
        }
    }

    StaffResourceEntity findResourceSafe(UUID tenantId, UUID resourceId) {
        return resourceRepository.findByTenantIdAndId(tenantId, resourceId).orElse(null);
    }

    StaffResourceEntity requireResource(UUID tenantId, UUID resourceId) {
        return resourceRepository.findByTenantIdAndId(tenantId, resourceId)
                .orElseThrow(() -> new ResourceNotFoundException("Resource not found in this business."));
    }

    StaffResourceEntity requireActiveResourceInBranch(UUID tenantId, UUID branchId, UUID resourceId) {
        StaffResourceEntity resource = requireResource(tenantId, resourceId);
        if (!resource.isActive() || resource.getArchivedAt() != null) {
            throw new ConflictException("Selected resource is inactive.");
        }
        if (!resource.getBranchId().equals(branchId)) {
            throw new ConflictException("Selected resource does not belong to the requested branch.");
        }
        return resource;
    }

    boolean isResourceEligibleForService(UUID tenantId, UUID resourceId, UUID serviceId) {
        List<ResourceServiceEntity> mappings = resourceServiceRepository.findByTenantIdAndResourceId(tenantId, resourceId);
        if (mappings.isEmpty()) {
            // If no explicit restrictions exist on the resource, treat it as eligible for any active service.
            return true;
        }
        return mappings.stream().anyMatch(m -> m.getServiceId().equals(serviceId));
    }

    private BookingDtos.StaffResourceResponse toResourceResponse(UUID tenantId, StaffResourceEntity r, Map<UUID, String> branchNames) {
        List<UUID> serviceIds = resourceServiceRepository.findByTenantIdAndResourceId(tenantId, r.getId()).stream()
                .map(ResourceServiceEntity::getServiceId).toList();
        return new BookingDtos.StaffResourceResponse(
                r.getId(), r.getTenantId(), r.getBranchId(), branchNames.getOrDefault(r.getBranchId(), "Branch"),
                r.getUserId(), r.getName(), r.getRoleTitle(), r.isActive(), serviceIds, r.getCreatedAt(), r.getArchivedAt()
        );
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    public record BranchHoursInput(int dayOfWeek, LocalTime openTime, LocalTime closeTime, boolean closed) {}
    public record AvailabilityWindowInput(int dayOfWeek, LocalTime startTime, LocalTime endTime, Integer slotIntervalMinutes) {}
}
