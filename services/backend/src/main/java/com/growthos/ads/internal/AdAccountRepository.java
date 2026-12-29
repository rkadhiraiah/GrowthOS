package com.growthos.ads.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface AdAccountRepository extends JpaRepository<AdAccountEntity, UUID> {
    List<AdAccountEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
    Optional<AdAccountEntity> findByTenantIdAndId(UUID tenantId, UUID id);
    Optional<AdAccountEntity> findByTenantIdAndConnectionIdAndProviderAccountId(UUID tenantId, UUID connectionId, String providerAccountId);
}
