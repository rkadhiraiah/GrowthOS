package com.growthos.ads.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface LeadAttributionRepository extends JpaRepository<LeadAttributionEntity, UUID> {
    List<LeadAttributionEntity> findByTenantIdOrderByAttributedAtDesc(UUID tenantId);
    List<LeadAttributionEntity> findByTenantIdAndCustomerIdOrderByAttributedAtDesc(UUID tenantId, UUID customerId);
    Optional<LeadAttributionEntity> findByTenantIdAndLeadId(UUID tenantId, UUID leadId);
    Optional<LeadAttributionEntity> findByTenantIdAndIdempotencyKey(UUID tenantId, String idempotencyKey);
}
