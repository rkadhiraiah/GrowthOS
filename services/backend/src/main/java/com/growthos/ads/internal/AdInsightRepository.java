package com.growthos.ads.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface AdInsightRepository extends JpaRepository<AdInsightEntity, UUID> {
    List<AdInsightEntity> findByTenantIdAndCampaignIdOrderByMetricDateDesc(UUID tenantId, UUID campaignId);
    List<AdInsightEntity> findByTenantId(UUID tenantId);
    Optional<AdInsightEntity> findByTenantIdAndCampaignIdAndMetricDateAndSourceKind(UUID tenantId, UUID campaignId, LocalDate metricDate, String sourceKind);
}
