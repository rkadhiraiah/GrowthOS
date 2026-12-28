package com.growthos.booking.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface ServiceRepository extends JpaRepository<ServiceEntity, UUID> {
    List<ServiceEntity> findByTenantIdOrderByNameAsc(UUID tenantId);
    Optional<ServiceEntity> findByTenantIdAndId(UUID tenantId, UUID id);
}
