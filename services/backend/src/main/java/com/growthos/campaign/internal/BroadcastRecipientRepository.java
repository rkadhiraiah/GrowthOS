package com.growthos.campaign.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface BroadcastRecipientRepository extends JpaRepository<BroadcastRecipientEntity, UUID> {
    List<BroadcastRecipientEntity> findByTenantIdAndCampaignIdOrderByCreatedAtAsc(UUID tenantId, UUID campaignId);
    Optional<BroadcastRecipientEntity> findByTenantIdAndId(UUID tenantId, UUID id);
    long countByTenantIdAndCampaignId(UUID tenantId, UUID campaignId);
    long countByTenantIdAndCampaignIdAndStatus(UUID tenantId, UUID campaignId, String status);
    long countByTenantIdAndCampaignIdAndDispatchedAtAfter(UUID tenantId, UUID campaignId, Instant since);
}
