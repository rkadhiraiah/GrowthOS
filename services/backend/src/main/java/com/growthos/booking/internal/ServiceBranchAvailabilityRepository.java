package com.growthos.booking.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface ServiceBranchAvailabilityRepository extends JpaRepository<ServiceBranchAvailabilityEntity, ServiceBranchAvailabilityEntity.Key> {
    List<ServiceBranchAvailabilityEntity> findByTenantIdAndServiceId(UUID tenantId, UUID serviceId);
    List<ServiceBranchAvailabilityEntity> findByTenantIdAndBranchId(UUID tenantId, UUID branchId);
    Optional<ServiceBranchAvailabilityEntity> findByTenantIdAndServiceIdAndBranchId(UUID tenantId, UUID serviceId, UUID branchId);
}
