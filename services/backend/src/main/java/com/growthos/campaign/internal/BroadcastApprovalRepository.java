package com.growthos.campaign.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface BroadcastApprovalRepository extends JpaRepository<BroadcastApprovalEntity, UUID> {
    List<BroadcastApprovalEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
    List<BroadcastApprovalEntity> findByTenantIdAndCampaignIdOrderByCreatedAtDesc(UUID tenantId, UUID campaignId);
    Optional<BroadcastApprovalEntity> findByTenantIdAndId(UUID tenantId, UUID id);
}
