package com.growthos.ads.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface AdConnectionRepository extends JpaRepository<AdConnectionEntity, UUID> {
    List<AdConnectionEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
    Optional<AdConnectionEntity> findByTenantIdAndId(UUID tenantId, UUID id);
    boolean existsByTenantIdAndConnectionKey(UUID tenantId, String connectionKey);
}
