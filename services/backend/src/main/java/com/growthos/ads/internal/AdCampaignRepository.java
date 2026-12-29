package com.growthos.ads.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface AdCampaignRepository extends JpaRepository<AdCampaignEntity, UUID> {
    List<AdCampaignEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
    Optional<AdCampaignEntity> findByTenantIdAndId(UUID tenantId, UUID id);
    Optional<AdCampaignEntity> findByTenantIdAndAdAccountIdAndProviderCampaignId(UUID tenantId, UUID adAccountId, String providerCampaignId);
}
