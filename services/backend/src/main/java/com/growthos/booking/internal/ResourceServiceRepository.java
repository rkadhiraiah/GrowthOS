package com.growthos.booking.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface ResourceServiceRepository extends JpaRepository<ResourceServiceEntity, ResourceServiceEntity.Key> {
    List<ResourceServiceEntity> findByTenantIdAndResourceId(UUID tenantId, UUID resourceId);
    List<ResourceServiceEntity> findByTenantIdAndServiceId(UUID tenantId, UUID serviceId);
    boolean existsByTenantIdAndResourceIdAndServiceId(UUID tenantId, UUID resourceId, UUID serviceId);
    void deleteByTenantIdAndResourceId(UUID tenantId, UUID resourceId);
}
