package com.growthos.campaign.internal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class DispatchJobService {

    private final DispatchJobRepository jobRepository;

    DispatchJobService(DispatchJobRepository jobRepository) {
        this.jobRepository = jobRepository;
    }

    @Transactional
    List<DispatchJobEntity> claimDueForCampaign(UUID tenantId, UUID campaignId, String workerId, int batchSize) {
        Instant now = Instant.now();
        List<DispatchJobEntity> claimed = jobRepository.claimDueJobsForCampaign(tenantId, campaignId, now, Math.max(1, batchSize));
        for (DispatchJobEntity job : claimed) {
            job.markAttemptStarted(workerId, now);
        }
        return jobRepository.saveAllAndFlush(claimed);
    }

    @Transactional
    void cancelPendingForCampaign(UUID tenantId, UUID campaignId) {
        Instant now = Instant.now();
        for (DispatchJobEntity job : jobRepository.findByTenantIdAndCampaignId(tenantId, campaignId)) {
            if ("PENDING".equals(job.getStatus()) || "RETRY_SCHEDULED".equals(job.getStatus())) {
                job.markOutcome("CANCELLED", null, "CAMPAIGN_CANCELLED", "Campaign was cancelled before dispatch.", now);
                jobRepository.save(job);
            }
        }
    }
}
