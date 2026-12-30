package com.growthos.campaign.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface DispatchJobRepository extends JpaRepository<DispatchJobEntity, UUID> {

    Optional<DispatchJobEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    Optional<DispatchJobEntity> findByTenantIdAndIdempotencyKey(UUID tenantId, String idempotencyKey);

    List<DispatchJobEntity> findByTenantIdAndCampaignId(UUID tenantId, UUID campaignId);

    @Query("""
            SELECT j FROM DispatchJobEntity j
            WHERE j.tenantId = :tenantId
              AND j.campaignId = :campaignId
              AND j.status = 'PROCESSING'
              AND j.lockedAt IS NOT NULL
              AND j.lockedAt < :cutoff
            """)
    List<DispatchJobEntity> findStaleProcessingForCampaign(
            @Param("tenantId") UUID tenantId,
            @Param("campaignId") UUID campaignId,
            @Param("cutoff") Instant cutoff
    );

    long countByTenantIdAndCampaignIdAndStatusIn(UUID tenantId, UUID campaignId, List<String> statuses);

    @Query(value = """
            SELECT * FROM dispatch_jobs
            WHERE status IN ('PENDING', 'RETRY_SCHEDULED')
              AND next_run_at <= :now
              AND tenant_id = :tenantId
              AND campaign_id = :campaignId
            ORDER BY next_run_at ASC
            LIMIT :batchSize
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<DispatchJobEntity> claimDueJobsForCampaign(
            @Param("tenantId") UUID tenantId,
            @Param("campaignId") UUID campaignId,
            @Param("now") Instant now,
            @Param("batchSize") int batchSize
    );

    @Query(value = """
            SELECT * FROM dispatch_jobs
            WHERE status IN ('PENDING', 'RETRY_SCHEDULED')
              AND next_run_at <= :now
            ORDER BY next_run_at ASC
            LIMIT :batchSize
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<DispatchJobEntity> claimDueJobsGlobal(
            @Param("now") Instant now,
            @Param("batchSize") int batchSize
    );
}
