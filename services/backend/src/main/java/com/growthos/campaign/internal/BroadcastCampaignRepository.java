package com.growthos.campaign.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface BroadcastCampaignRepository extends JpaRepository<BroadcastCampaignEntity, UUID> {
    List<BroadcastCampaignEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
    Optional<BroadcastCampaignEntity> findByTenantIdAndId(UUID tenantId, UUID id);
}
