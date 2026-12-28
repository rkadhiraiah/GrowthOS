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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ServiceCatalogueService {

    private final ServiceCategoryRepository categoryRepository;
    private final ServiceRepository serviceRepository;
    private final ServiceBranchAvailabilityRepository branchAvailabilityRepository;
    private final BranchLookupService branchLookup;
    private final TenantAuthorizationService tenantAuth;
    private final AuditService auditService;

    ServiceCatalogueService(
            ServiceCategoryRepository categoryRepository,
            ServiceRepository serviceRepository,
            ServiceBranchAvailabilityRepository branchAvailabilityRepository,
            BranchLookupService branchLookup,
            TenantAuthorizationService tenantAuth,
            AuditService auditService
    ) {
        this.categoryRepository = categoryRepository;
        this.serviceRepository = serviceRepository;
        this.branchAvailabilityRepository = branchAvailabilityRepository;
        this.branchLookup = branchLookup;
        this.tenantAuth = tenantAuth;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<BookingDtos.ServiceCategoryResponse> listCategories(AuthenticatedUser actor, UUID tenantId, boolean includeArchived) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        List<ServiceCategoryEntity> list = includeArchived
                ? categoryRepository.findByTenantIdOrderBySortOrderAscNameAsc(tenantId)
                : categoryRepository.findByTenantIdAndArchivedAtIsNullOrderBySortOrderAscNameAsc(tenantId);
        return list.stream().map(this::toCategoryResponse).toList();
    }

    @Transactional
    public BookingDtos.ServiceCategoryResponse createCategory(
            AuthenticatedUser actor, UUID tenantId, String name, String description, Integer sortOrder
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        String trimmed = name.trim();
        if (categoryRepository.existsByTenantIdAndNameIgnoreCaseAndArchivedAtIsNull(tenantId, trimmed)) {
            throw new ConflictException("Service category '" + trimmed + "' already exists.");
        }
        ServiceCategoryEntity entity = new ServiceCategoryEntity(
                UUID.randomUUID(), tenantId, trimmed, blankToNull(description), sortOrder == null ? 0 : sortOrder, Instant.now()
        );
        categoryRepository.save(entity);
        auditService.record(tenantId, "USER", actor.userId().toString(), "SERVICE_CATEGORY_CREATED",
                "SERVICE_CATEGORY", entity.getId().toString(), Map.of("name", trimmed));
        return toCategoryResponse(entity);
    }

    @Transactional
    public BookingDtos.ServiceCategoryResponse archiveCategory(AuthenticatedUser actor, UUID tenantId, UUID categoryId) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        ServiceCategoryEntity entity = categoryRepository.findByTenantIdAndId(tenantId, categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Service category not found."));
        if (entity.getArchivedAt() == null) {
            entity.archive(Instant.now());
            categoryRepository.save(entity);
            auditService.record(tenantId, "USER", actor.userId().toString(), "SERVICE_CATEGORY_ARCHIVED",
                    "SERVICE_CATEGORY", entity.getId().toString(), Map.of("name", entity.getName()));
        }
        return toCategoryResponse(entity);
    }

    @Transactional(readOnly = true)
    public List<BookingDtos.ServiceResponse> listServices(
            AuthenticatedUser actor, UUID tenantId, String q, UUID categoryId, UUID branchId, boolean includeArchived
    ) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        Map<UUID, String> categoryNames = categoryRepository.findByTenantIdOrderBySortOrderAscNameAsc(tenantId).stream()
                .collect(Collectors.toMap(ServiceCategoryEntity::getId, ServiceCategoryEntity::getName));
        Map<UUID, String> branchNames = branchLookup.listBranches(tenantId).stream()
                .collect(Collectors.toMap(BranchLookupService.BranchInfo::id, BranchLookupService.BranchInfo::name));

        String query = (q == null || q.isBlank()) ? null : q.trim().toLowerCase(Locale.ROOT);

        return serviceRepository.findByTenantIdOrderByNameAsc(tenantId).stream()
                .filter(s -> includeArchived || s.getArchivedAt() == null)
                .filter(s -> categoryId == null || categoryId.equals(s.getCategoryId()))
                .filter(s -> query == null || s.getName().toLowerCase(Locale.ROOT).contains(query)
                        || (s.getDescription() != null && s.getDescription().toLowerCase(Locale.ROOT).contains(query)))
                .map(s -> toServiceResponse(tenantId, s, categoryNames, branchNames))
                .filter(s -> branchId == null || s.branches().stream().anyMatch(b -> b.branchId().equals(branchId) && b.available()))
                .toList();
    }

    @Transactional
    public BookingDtos.ServiceResponse createService(
            AuthenticatedUser actor, UUID tenantId, UUID categoryId, String name, String description,
            int durationMinutes, Integer bufferMinutes, long priceMinorUnits, String currency, List<UUID> branchIds
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        validateServiceInputs(durationMinutes, bufferMinutes == null ? 0 : bufferMinutes, priceMinorUnits);
        if (categoryId != null) {
            categoryRepository.findByTenantIdAndId(tenantId, categoryId)
                    .orElseThrow(() -> new ResourceNotFoundException("Service category not found in this business."));
        }
        String cur = normalizeCurrency(currency);
        Instant now = Instant.now();
        ServiceEntity service = new ServiceEntity(
                UUID.randomUUID(), tenantId, categoryId, name.trim(), blankToNull(description),
                durationMinutes, bufferMinutes == null ? 0 : bufferMinutes, priceMinorUnits, cur, now
        );
        serviceRepository.save(service);

        // Assign to specified branches or default to all active branches of the tenant.
        List<UUID> targets = (branchIds == null || branchIds.isEmpty())
                ? branchLookup.listBranches(tenantId).stream().filter(BranchLookupService.BranchInfo::active).map(BranchLookupService.BranchInfo::id).toList()
                : branchIds;
        for (UUID bId : targets) {
            branchLookup.findBranch(tenantId, bId)
                    .orElseThrow(() -> new ResourceNotFoundException("Branch not found in this business."));
            branchAvailabilityRepository.save(new ServiceBranchAvailabilityEntity(tenantId, service.getId(), bId, true, null, now));
        }

        auditService.record(tenantId, "USER", actor.userId().toString(), "SERVICE_CREATED",
                "SERVICE", service.getId().toString(),
                Map.of("name", service.getName(), "durationMinutes", durationMinutes, "priceMinorUnits", priceMinorUnits, "currency", cur));

        return toServiceResponse(tenantId, service);
    }

    @Transactional
    public BookingDtos.ServiceResponse updateService(
            AuthenticatedUser actor, UUID tenantId, UUID serviceId, UUID categoryId, String name, String description,
            int durationMinutes, Integer bufferMinutes, long priceMinorUnits, String currency
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        ServiceEntity service = serviceRepository.findByTenantIdAndId(tenantId, serviceId)
                .orElseThrow(() -> new ResourceNotFoundException("Service not found."));
        if (service.getArchivedAt() != null) {
            throw new ConflictException("Archived services cannot be modified.");
        }
        validateServiceInputs(durationMinutes, bufferMinutes == null ? 0 : bufferMinutes, priceMinorUnits);
        if (categoryId != null) {
            categoryRepository.findByTenantIdAndId(tenantId, categoryId)
                    .orElseThrow(() -> new ResourceNotFoundException("Service category not found in this business."));
        }
        String cur = normalizeCurrency(currency);
        service.update(categoryId, name.trim(), blankToNull(description),
                durationMinutes, bufferMinutes == null ? 0 : bufferMinutes, priceMinorUnits, cur, Instant.now());
        serviceRepository.save(service);

        auditService.record(tenantId, "USER", actor.userId().toString(), "SERVICE_UPDATED",
                "SERVICE", service.getId().toString(),
                Map.of("name", service.getName(), "durationMinutes", durationMinutes, "priceMinorUnits", priceMinorUnits));

        return toServiceResponse(tenantId, service);
    }

    @Transactional
    public BookingDtos.ServiceResponse setBranchAvailability(
            AuthenticatedUser actor, UUID tenantId, UUID serviceId, UUID branchId, boolean available, Long overridePriceMinorUnits
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        ServiceEntity service = serviceRepository.findByTenantIdAndId(tenantId, serviceId)
                .orElseThrow(() -> new ResourceNotFoundException("Service not found."));
        branchLookup.findBranch(tenantId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found in this business."));
        if (overridePriceMinorUnits != null && overridePriceMinorUnits < 0) {
            throw new IllegalArgumentException("Override price cannot be negative.");
        }

        Instant now = Instant.now();
        ServiceBranchAvailabilityEntity row = branchAvailabilityRepository
                .findByTenantIdAndServiceIdAndBranchId(tenantId, serviceId, branchId)
                .orElse(null);
        if (row == null) {
            row = new ServiceBranchAvailabilityEntity(tenantId, serviceId, branchId, available, overridePriceMinorUnits, now);
        } else {
            row.update(available, overridePriceMinorUnits, now);
        }
        branchAvailabilityRepository.save(row);

        auditService.record(tenantId, "USER", actor.userId().toString(), "SERVICE_BRANCH_UPDATED",
                "SERVICE", serviceId.toString(),
                Map.of("branchId", branchId.toString(), "available", available));

        return toServiceResponse(tenantId, service);
    }

    @Transactional
    public BookingDtos.ServiceResponse archiveService(AuthenticatedUser actor, UUID tenantId, UUID serviceId) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        ServiceEntity service = serviceRepository.findByTenantIdAndId(tenantId, serviceId)
                .orElseThrow(() -> new ResourceNotFoundException("Service not found."));
        if (service.getArchivedAt() == null) {
            service.archive(Instant.now());
            serviceRepository.save(service);
            auditService.record(tenantId, "USER", actor.userId().toString(), "SERVICE_ARCHIVED",
                    "SERVICE", service.getId().toString(), Map.of("name", service.getName()));
        }
        return toServiceResponse(tenantId, service);
    }

    ServiceEntity requireActiveService(UUID tenantId, UUID serviceId) {
        ServiceEntity service = serviceRepository.findByTenantIdAndId(tenantId, serviceId)
                .orElseThrow(() -> new ResourceNotFoundException("Service not found in this business."));
        if (!service.isActive() || service.getArchivedAt() != null) {
            throw new ConflictException("Service is archived or inactive and cannot be booked.");
        }
        return service;
    }

    ServiceEntity requireActiveServiceSafe(UUID tenantId, UUID serviceId) {
        return serviceRepository.findByTenantIdAndId(tenantId, serviceId).orElse(null);
    }

    long resolveBranchPrice(UUID tenantId, ServiceEntity service, UUID branchId) {
        List<ServiceBranchAvailabilityEntity> allRows = branchAvailabilityRepository.findByTenantIdAndServiceId(tenantId, service.getId());
        ServiceBranchAvailabilityEntity sba = allRows.stream()
                .filter(r -> r.getBranchId().equals(branchId))
                .findFirst()
                .orElse(null);
        if (sba != null) {
            if (!sba.isAvailable()) {
                throw new ConflictException("Service is not available at the selected branch.");
            }
            if (sba.getOverridePriceMinorUnits() != null) {
                return sba.getOverridePriceMinorUnits();
            }
            return service.getPriceMinorUnits();
        }
        if (!allRows.isEmpty()) {
            throw new ConflictException("Service is not assigned to the selected branch.");
        }
        return service.getPriceMinorUnits();
    }

    private BookingDtos.ServiceResponse toServiceResponse(UUID tenantId, ServiceEntity s) {
        Map<UUID, String> categoryNames = categoryRepository.findByTenantIdOrderBySortOrderAscNameAsc(tenantId).stream()
                .collect(Collectors.toMap(ServiceCategoryEntity::getId, ServiceCategoryEntity::getName));
        Map<UUID, String> branchNames = branchLookup.listBranches(tenantId).stream()
                .collect(Collectors.toMap(BranchLookupService.BranchInfo::id, BranchLookupService.BranchInfo::name));
        return toServiceResponse(tenantId, s, categoryNames, branchNames);
    }

    private BookingDtos.ServiceResponse toServiceResponse(
            UUID tenantId, ServiceEntity s, Map<UUID, String> categoryNames, Map<UUID, String> branchNames
    ) {
        List<BookingDtos.BranchAvailabilityView> branches = branchAvailabilityRepository.findByTenantIdAndServiceId(tenantId, s.getId()).stream()
                .map(b -> new BookingDtos.BranchAvailabilityView(
                        b.getBranchId(), branchNames.getOrDefault(b.getBranchId(), "Branch"),
                        b.isAvailable(), b.getOverridePriceMinorUnits()
                ))
                .toList();
        return new BookingDtos.ServiceResponse(
                s.getId(), s.getTenantId(), s.getCategoryId(),
                s.getCategoryId() == null ? null : categoryNames.get(s.getCategoryId()),
                s.getName(), s.getDescription(), s.getDurationMinutes(), s.getBufferMinutes(),
                s.getPriceMinorUnits(), s.getCurrency().trim(), s.isActive(),
                s.getCreatedAt(), s.getUpdatedAt(), s.getArchivedAt(), branches
        );
    }

    private BookingDtos.ServiceCategoryResponse toCategoryResponse(ServiceCategoryEntity c) {
        return new BookingDtos.ServiceCategoryResponse(
                c.getId(), c.getName(), c.getDescription(), c.getSortOrder(), c.isActive(), c.getCreatedAt(), c.getArchivedAt()
        );
    }

    private void validateServiceInputs(int durationMinutes, int bufferMinutes, long priceMinorUnits) {
        if (durationMinutes <= 0 || durationMinutes > 1440) {
            throw new IllegalArgumentException("Service duration must be between 1 and 1440 minutes.");
        }
        if (bufferMinutes < 0 || bufferMinutes > 240) {
            throw new IllegalArgumentException("Buffer minutes must be between 0 and 240.");
        }
        if (priceMinorUnits < 0) {
            throw new IllegalArgumentException("Service price cannot be negative.");
        }
    }

    private String normalizeCurrency(String raw) {
        String cur = (raw == null || raw.isBlank()) ? "INR" : raw.trim().toUpperCase(Locale.ROOT);
        if (cur.length() != 3) {
            throw new IllegalArgumentException("Currency must be a 3-letter ISO code.");
        }
        return cur;
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
