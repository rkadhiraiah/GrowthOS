package com.growthos.ads.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface AdApprovalRepository extends JpaRepository<AdApprovalEntity, UUID> {
    List<AdApprovalEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
    List<AdApprovalEntity> findByTenantIdAndCampaignIdOrderByCreatedAtDesc(UUID tenantId, UUID campaignId);
    Optional<AdApprovalEntity> findByTenantIdAndId(UUID tenantId, UUID id);
}
