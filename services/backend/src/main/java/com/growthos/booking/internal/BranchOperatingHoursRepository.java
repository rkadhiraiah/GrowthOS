package com.growthos.booking.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface BranchOperatingHoursRepository extends JpaRepository<BranchOperatingHoursEntity, UUID> {
    List<BranchOperatingHoursEntity> findByTenantIdAndBranchIdOrderByDayOfWeekAsc(UUID tenantId, UUID branchId);
    Optional<BranchOperatingHoursEntity> findByTenantIdAndBranchIdAndDayOfWeek(UUID tenantId, UUID branchId, short dayOfWeek);
}
