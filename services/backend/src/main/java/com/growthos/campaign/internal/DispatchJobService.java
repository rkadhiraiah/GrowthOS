package com.growthos.campaign.internal;

import com.growthos.shared.audit.AuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class DispatchJobService {

    static final Duration DEFAULT_LOCK_LEASE = Duration.ofMinutes(5);

    private final DispatchJobRepository jobRepository;
    private final BroadcastRecipientRepository recipientRepository;
    private final DispatchAttemptRepository attemptRepository;
    private final AuditService auditService;

    DispatchJobService(
            DispatchJobRepository jobRepository,
            BroadcastRecipientRepository recipientRepository,
            DispatchAttemptRepository attemptRepository,
            AuditService auditService
    ) {
        this.jobRepository = jobRepository;
        this.recipientRepository = recipientRepository;
        this.attemptRepository = attemptRepository;
        this.auditService = auditService;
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

    /**
     * Moves orphaned PROCESSING jobs whose worker lease expired into PENDING_RECONCILIATION.
     * Never blindly re-queues back to PENDING because the crashed worker may have already handed
     * the message to the external provider (EC-020 / EC-035).
     */
    @Transactional
    int recoverStaleProcessingJobs(UUID tenantId, UUID campaignId, Duration leaseTimeout) {
        Instant now = Instant.now();
        Instant cutoff = now.minus(leaseTimeout == null ? DEFAULT_LOCK_LEASE : leaseTimeout);
        List<DispatchJobEntity> stale = jobRepository.findStaleProcessingForCampaign(tenantId, campaignId, cutoff);
        for (DispatchJobEntity job : stale) {
            String reason = "Worker lease expired while PROCESSING; moved to PENDING_RECONCILIATION to avoid duplicate send.";
            job.markOutcome("PENDING_RECONCILIATION", null, "WORKER_CRASH_OR_TIMEOUT", reason, now);
            jobRepository.save(job);

            recipientRepository.findByTenantIdAndId(tenantId, job.getRecipientId()).ifPresent(r -> {
                if ("QUEUED".equals(r.getStatus())) {
                    r.markStatus("PENDING_RECONCILIATION", reason, now);
                    recipientRepository.save(r);
                }
            });
            attemptRepository.save(new DispatchAttemptEntity(
                    UUID.randomUUID(), tenantId, job.getId(), job.getAttemptCount(),
                    "WORKER_LOST", null, "WORKER_CRASH_OR_TIMEOUT", reason, false, 0L, now
            ));
            auditService.recordSecurityEvent(tenantId, "SYSTEM", "dispatch-recovery",
                    "BROADCAST_STALE_JOB_RECOVERED", "DISPATCH_JOB", job.getId().toString(),
                    Map.of("campaignId", campaignId.toString(), "newStatus", "PENDING_RECONCILIATION"));
        }
        return stale.size();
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
