package com.growthos.ads.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface AdSyncJobRepository extends JpaRepository<AdSyncJobEntity, UUID> {
    List<AdSyncJobEntity> findByTenantIdOrderByStartedAtDesc(UUID tenantId);
    Optional<AdSyncJobEntity> findByTenantIdAndIdempotencyKey(UUID tenantId, String idempotencyKey);
}
