package com.growthos.ads.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface ConversionEventRepository extends JpaRepository<ConversionEventEntity, UUID> {
    List<ConversionEventEntity> findByTenantIdOrderByOccurredAtDesc(UUID tenantId);
    Optional<ConversionEventEntity> findByTenantIdAndIdempotencyKey(UUID tenantId, String idempotencyKey);
}
