package com.growthos.ads.internal;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface AdApprovalRepository extends JpaRepository<AdApprovalEntity, UUID> {
    List<AdApprovalEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
    List<AdApprovalEntity> findByTenantIdAndCampaignIdOrderByCreatedAtDesc(UUID tenantId, UUID campaignId);
    Optional<AdApprovalEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM AdApprovalEntity a WHERE a.tenantId = :tenantId AND a.id = :id")
    Optional<AdApprovalEntity> findByTenantIdAndIdForUpdate(@Param("tenantId") UUID tenantId, @Param("id") UUID id);
}
