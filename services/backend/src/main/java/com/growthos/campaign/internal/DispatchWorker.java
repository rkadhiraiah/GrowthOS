package com.growthos.campaign.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.messaging.api.BroadcastMessagingPort;
import com.growthos.shared.audit.AuditService;
import com.growthos.shared.web.ConflictException;
import com.growthos.shared.web.ResourceNotFoundException;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class DispatchWorker {

    private final BroadcastCampaignRepository campaignRepository;
    private final BroadcastRecipientRepository recipientRepository;
    private final DispatchJobRepository jobRepository;
    private final DispatchAttemptRepository attemptRepository;
    private final DispatchJobService dispatchJobService;
    private final ConsentEligibilityService consentEligibilityService;
    private final DeadLetterService deadLetterService;
    private final RetryPolicy retryPolicy;
    private final BroadcastMessagingPort messagingPort;
    private final TenantAuthorizationService tenantAuth;
    private final AuditService auditService;

    DispatchWorker(
            BroadcastCampaignRepository campaignRepository,
            BroadcastRecipientRepository recipientRepository,
            DispatchJobRepository jobRepository,
            DispatchAttemptRepository attemptRepository,
            DispatchJobService dispatchJobService,
            ConsentEligibilityService consentEligibilityService,
            DeadLetterService deadLetterService,
            RetryPolicy retryPolicy,
            BroadcastMessagingPort messagingPort,
            TenantAuthorizationService tenantAuth,
            AuditService auditService
    ) {
        this.campaignRepository = campaignRepository;
        this.recipientRepository = recipientRepository;
        this.jobRepository = jobRepository;
        this.attemptRepository = attemptRepository;
        this.dispatchJobService = dispatchJobService;
        this.consentEligibilityService = consentEligibilityService;
        this.deadLetterService = deadLetterService;
        this.retryPolicy = retryPolicy;
        this.messagingPort = messagingPort;
        this.tenantAuth = tenantAuth;
        this.auditService = auditService;
    }

    /**
     * Triggered manually by an authorized manager (or by a worker thread in tests/scheduler).
     * Uses PostgreSQL FOR UPDATE SKIP LOCKED inside DispatchJobService so concurrent workers never double-claim a job.
     */
    public BroadcastDtos.DispatchRunResponse runCampaignDispatch(AuthenticatedUser actor, UUID tenantId, UUID campaignId, int batchSize) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        return executeBatchForCampaign(tenantId, campaignId, "api-" + actor.userId(), batchSize);
    }

    public BroadcastDtos.DispatchRunResponse executeBatchForCampaign(UUID tenantId, UUID campaignId, String workerId, int batchSize) {
        BroadcastCampaignEntity campaign = campaignRepository.findByTenantIdAndId(tenantId, campaignId)
                .orElseThrow(() -> new ResourceNotFoundException("Broadcast campaign not found."));

        if ("PAUSED".equals(campaign.getStatus()) || "CANCELLED".equals(campaign.getStatus())) {
            throw new ConflictException("Campaign is " + campaign.getStatus() + " and cannot dispatch.");
        }
        if (!"SCHEDULED".equals(campaign.getStatus()) && !"RUNNING".equals(campaign.getStatus())) {
            throw new ConflictException("Campaign must be SCHEDULED or RUNNING to dispatch (current: " + campaign.getStatus() + ").");
        }

        BroadcastMessagingPort.TemplateInfo template = messagingPort.findTemplate(tenantId, campaign.getTemplateId())
                .orElseThrow(() -> new ResourceNotFoundException("Message template not found."));

        Instant now = Instant.now();
        long sentLastMinute = recipientRepository.countByTenantIdAndCampaignIdAndDispatchedAtAfter(
                tenantId, campaignId, now.minus(Duration.ofMinutes(1))
        );
        int remainingRateBudget = Math.max(0, campaign.getRateLimitPerMinute() - (int) sentLastMinute);
        if (remainingRateBudget == 0) {
            return new BroadcastDtos.DispatchRunResponse(0, 0, 0, 0, 0, 0);
        }

        int effectiveBatch = Math.min(Math.max(1, batchSize), remainingRateBudget);
        // EC-020 / EC-035: move any stale PROCESSING jobs from crashed workers into PENDING_RECONCILIATION.
        int recoveredStale = dispatchJobService.recoverStaleProcessingJobs(tenantId, campaignId, DispatchJobService.DEFAULT_LOCK_LEASE);
        List<DispatchJobEntity> claimed = dispatchJobService.claimDueForCampaign(tenantId, campaignId, workerId, effectiveBatch);
        if (claimed.isEmpty()) {
            maybeFinalizeCampaign(tenantId, campaignId, now);
            return new BroadcastDtos.DispatchRunResponse(0, 0, 0, 0, 0, recoveredStale);
        }

        if ("SCHEDULED".equals(campaign.getStatus())) {
            campaign.markRunning(now);
            campaignRepository.save(campaign);
        }

        int sent = 0;
        int skippedConsent = 0;
        int retried = 0;
        int deadLettered = 0;
        int pendingRecon = recoveredStale;

        String renderedBody = CampaignCanonicalHasher.renderTemplate(template.bodyTemplate(), campaign.getTemplateParamsJson());

        for (DispatchJobEntity job : claimed) {
            int[] outcomeCounts = processSingleJob(campaign, template, renderedBody, job);
            sent += outcomeCounts[0];
            skippedConsent += outcomeCounts[1];
            retried += outcomeCounts[2];
            deadLettered += outcomeCounts[3];
            pendingRecon += outcomeCounts[4];
        }

        maybeFinalizeCampaign(tenantId, campaignId, Instant.now());
        return new BroadcastDtos.DispatchRunResponse(claimed.size(), sent, skippedConsent, retried, deadLettered, pendingRecon);
    }

    @Transactional
    int[] processSingleJob(
            BroadcastCampaignEntity campaign,
            BroadcastMessagingPort.TemplateInfo template,
            String renderedBody,
            DispatchJobEntity job
    ) {
        int[] counts = new int[5]; // sent, skippedConsent, retried, deadLettered, pendingRecon
        Instant start = Instant.now();
        BroadcastRecipientEntity recipient = recipientRepository.findByTenantIdAndId(job.getTenantId(), job.getRecipientId())
                .orElseThrow(() -> new ResourceNotFoundException("Broadcast recipient not found."));

        // Mandatory safeguard: recheck live marketing consent immediately before dispatch.
        if (!consentEligibilityService.hasMarketingConsent(job.getTenantId(), recipient.getCustomerId())) {
            recipient.markStatus("SKIPPED_CONSENT_WITHDRAWN", "CONSENT_MISSING_AT_DISPATCH", start);
            recipientRepository.save(recipient);
            job.markOutcome("CANCELLED", null, "CONSENT_WITHDRAWN", "Skipped because customer consent was withdrawn prior to dispatch.", start);
            jobRepository.save(job);
            attemptRepository.save(new DispatchAttemptEntity(
                    UUID.randomUUID(), job.getTenantId(), job.getId(), job.getAttemptCount(),
                    "SKIPPED_CONSENT", null, "CONSENT_WITHDRAWN", "Consent withdrawn before dispatch.", false, 0L, start
            ));
            auditService.recordSecurityEvent(job.getTenantId(), "SYSTEM", "dispatch-worker",
                    "BROADCAST_RECIPIENT_SKIPPED_CONSENT", "BROADCAST_RECIPIENT", recipient.getId().toString(),
                    Map.of("campaignId", campaign.getId().toString(), "customerId", recipient.getCustomerId().toString()));
            counts[1] = 1;
            return counts;
        }

        BroadcastMessagingPort.DispatchResult result = messagingPort.dispatchTemplateMessage(
                new BroadcastMessagingPort.DispatchCommand(
                        campaign.getTenantId(),
                        campaign.getChannelConnectionId(),
                        recipient.getCustomerId(),
                        recipient.getPhoneNormalized(),
                        template.id(),
                        template.templateName(),
                        template.language(),
                        renderedBody,
                        job.getIdempotencyKey(),
                        recipient.getEstimatedCostMinor(),
                        campaign.getCurrency().trim()
                )
        );
        Instant end = Instant.now();
        long latencyMs = Math.max(0L, Duration.between(start, end).toMillis());

        switch (result.outcome()) {
            case SENT -> {
                recipient.markSent(result.messageId(), result.providerMessageId(), end);
                recipientRepository.save(recipient);
                job.markOutcome("SUCCEEDED", null, null, null, end);
                jobRepository.save(job);
                attemptRepository.save(new DispatchAttemptEntity(
                        UUID.randomUUID(), job.getTenantId(), job.getId(), job.getAttemptCount(),
                        "SENT", result.providerMessageId(), null, null, false, latencyMs, end
                ));
                counts[0] = 1;
            }
            case SKIPPED_NO_CONSENT -> {
                recipient.markStatus("SKIPPED_CONSENT_WITHDRAWN", result.errorMessage(), end);
                recipientRepository.save(recipient);
                job.markOutcome("CANCELLED", null, "NO_CONSENT", result.errorMessage(), end);
                jobRepository.save(job);
                attemptRepository.save(new DispatchAttemptEntity(
                        UUID.randomUUID(), job.getTenantId(), job.getId(), job.getAttemptCount(),
                        "SKIPPED_CONSENT", null, result.errorCode(), result.errorMessage(), false, latencyMs, end
                ));
                counts[1] = 1;
            }
            case AMBIGUOUS_OUTCOME -> {
                // Never blindly retry ambiguous provider outcomes to avoid duplicate customer messages.
                recipient.markPendingReconciliation(result.messageId(), result.errorMessage(), end);
                recipientRepository.save(recipient);
                job.markOutcome("PENDING_RECONCILIATION", null, result.errorCode(), result.errorMessage(), end);
                jobRepository.save(job);
                attemptRepository.save(new DispatchAttemptEntity(
                        UUID.randomUUID(), job.getTenantId(), job.getId(), job.getAttemptCount(),
                        "AMBIGUOUS_OUTCOME", null, result.errorCode(), result.errorMessage(), false, latencyMs, end
                ));
                counts[4] = 1;
            }
            case RETRYABLE_FAILURE -> {
                if (retryPolicy.shouldRetry(job.getAttemptCount(), job.getMaxAttempts(), true)) {
                    Instant next = retryPolicy.nextRunAt(end, job.getAttemptCount());
                    job.markOutcome("RETRY_SCHEDULED", next, result.errorCode(), result.errorMessage(), end);
                    jobRepository.save(job);
                    attemptRepository.save(new DispatchAttemptEntity(
                            UUID.randomUUID(), job.getTenantId(), job.getId(), job.getAttemptCount(),
                            "RETRYABLE_FAILURE", null, result.errorCode(), result.errorMessage(), true, latencyMs, end
                    ));
                    counts[2] = 1;
                } else {
                    sendToDeadLetter(recipient, job, result, latencyMs, end);
                    counts[3] = 1;
                }
            }
            case NON_RETRYABLE_FAILURE -> {
                sendToDeadLetter(recipient, job, result, latencyMs, end);
                counts[3] = 1;
            }
        }
        return counts;
    }

    @Transactional
    public int reconcileDeliveries(AuthenticatedUser actor, UUID tenantId, UUID campaignId) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        int updated = 0;
        Instant now = Instant.now();
        for (BroadcastRecipientEntity r : recipientRepository.findByTenantIdAndCampaignIdOrderByCreatedAtAsc(tenantId, campaignId)) {
            if (r.getMessageId() == null) {
                continue;
            }
            if (!"SENT".equals(r.getStatus()) && !"DELIVERED".equals(r.getStatus())) {
                continue;
            }
            var statusOpt = messagingPort.getMessageStatus(tenantId, r.getMessageId());
            if (statusOpt.isPresent()) {
                String msgStatus = statusOpt.get();
                if (("DELIVERED".equals(msgStatus) || "READ".equals(msgStatus) || "FAILED".equals(msgStatus))
                        && !msgStatus.equals(r.getStatus())) {
                    r.markStatus(msgStatus, null, now);
                    recipientRepository.save(r);
                    updated++;
                }
            }
        }
        return updated;
    }

    private void sendToDeadLetter(
            BroadcastRecipientEntity recipient, DispatchJobEntity job,
            BroadcastMessagingPort.DispatchResult result, long latencyMs, Instant now
    ) {
        recipient.markStatus("DEAD_LETTER", result.errorMessage(), now);
        recipientRepository.save(recipient);
        job.markOutcome("DEAD_LETTER", null, result.errorCode(), result.errorMessage(), now);
        jobRepository.save(job);
        attemptRepository.save(new DispatchAttemptEntity(
                UUID.randomUUID(), job.getTenantId(), job.getId(), job.getAttemptCount(),
                "DEAD_LETTER", null, result.errorCode(), result.errorMessage(), false, latencyMs, now
        ));
        deadLetterService.record(job, result.errorCode() == null ? "DISPATCH_FAILED" : result.errorCode(), result.errorMessage(), now);
    }

    @Transactional
    void maybeFinalizeCampaign(UUID tenantId, UUID campaignId, Instant now) {
        long openJobs = jobRepository.countByTenantIdAndCampaignIdAndStatusIn(
                tenantId, campaignId, List.of("PENDING", "RETRY_SCHEDULED", "PROCESSING", "PENDING_RECONCILIATION")
        );
        if (openJobs == 0) {
            campaignRepository.findByTenantIdAndId(tenantId, campaignId).ifPresent(c -> {
                if ("SCHEDULED".equals(c.getStatus()) || "RUNNING".equals(c.getStatus())) {
                    c.markCompleted(now);
                    campaignRepository.save(c);
                }
            });
        }
    }
}
