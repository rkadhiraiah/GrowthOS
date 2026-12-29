package com.growthos.campaign.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface DeadLetterJobRepository extends JpaRepository<DeadLetterJobEntity, UUID> {
    List<DeadLetterJobEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
    Optional<DeadLetterJobEntity> findByTenantIdAndId(UUID tenantId, UUID id);
    Optional<DeadLetterJobEntity> findByTenantIdAndJobId(UUID tenantId, UUID jobId);
    long countByTenantIdAndCampaignId(UUID tenantId, UUID campaignId);
}
