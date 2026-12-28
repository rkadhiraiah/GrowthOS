package com.growthos.booking.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface ServiceCategoryRepository extends JpaRepository<ServiceCategoryEntity, UUID> {
    List<ServiceCategoryEntity> findByTenantIdAndArchivedAtIsNullOrderBySortOrderAscNameAsc(UUID tenantId);
    List<ServiceCategoryEntity> findByTenantIdOrderBySortOrderAscNameAsc(UUID tenantId);
    Optional<ServiceCategoryEntity> findByTenantIdAndId(UUID tenantId, UUID id);
    boolean existsByTenantIdAndNameIgnoreCaseAndArchivedAtIsNull(UUID tenantId, String name);
}
