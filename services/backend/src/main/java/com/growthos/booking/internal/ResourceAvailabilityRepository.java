package com.growthos.booking.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface ResourceAvailabilityRepository extends JpaRepository<ResourceAvailabilityEntity, UUID> {
    List<ResourceAvailabilityEntity> findByTenantIdAndResourceIdAndActiveTrueOrderByDayOfWeekAscStartTimeAsc(UUID tenantId, UUID resourceId);
    List<ResourceAvailabilityEntity> findByTenantIdAndResourceIdAndDayOfWeekAndActiveTrueOrderByStartTimeAsc(UUID tenantId, UUID resourceId, short dayOfWeek);
    void deleteByTenantIdAndResourceId(UUID tenantId, UUID resourceId);
}
