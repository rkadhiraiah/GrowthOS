package com.growthos.campaign.internal;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface BroadcastApprovalRepository extends JpaRepository<BroadcastApprovalEntity, UUID> {
    List<BroadcastApprovalEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
    List<BroadcastApprovalEntity> findByTenantIdAndCampaignIdOrderByCreatedAtDesc(UUID tenantId, UUID campaignId);
    Optional<BroadcastApprovalEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM BroadcastApprovalEntity a WHERE a.tenantId = :tenantId AND a.id = :id")
    Optional<BroadcastApprovalEntity> findByTenantIdAndIdForUpdate(@Param("tenantId") UUID tenantId, @Param("id") UUID id);
}
