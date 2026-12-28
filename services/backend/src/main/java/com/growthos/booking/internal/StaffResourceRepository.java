package com.growthos.booking.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface StaffResourceRepository extends JpaRepository<StaffResourceEntity, UUID> {
    List<StaffResourceEntity> findByTenantIdOrderByNameAsc(UUID tenantId);
    List<StaffResourceEntity> findByTenantIdAndBranchIdAndActiveTrueOrderByNameAsc(UUID tenantId, UUID branchId);
    Optional<StaffResourceEntity> findByTenantIdAndId(UUID tenantId, UUID id);
}
