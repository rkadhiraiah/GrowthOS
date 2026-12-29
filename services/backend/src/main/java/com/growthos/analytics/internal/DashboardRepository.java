package com.growthos.analytics.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface DashboardRepository extends JpaRepository<DashboardEntity, UUID> {
    List<DashboardEntity> findByTenantIdAndArchivedAtIsNullOrderByCreatedAtDesc(UUID tenantId);
    Optional<DashboardEntity> findByTenantIdAndIdAndArchivedAtIsNull(UUID tenantId, UUID id);
    List<DashboardEntity> findByTenantIdAndOwnerUserIdAndIsDefaultTrueAndArchivedAtIsNull(UUID tenantId, UUID ownerUserId);
}
