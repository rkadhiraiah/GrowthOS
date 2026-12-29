package com.growthos.campaign.internal;

import com.growthos.crm.api.CrmAudiencePort;
import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.messaging.api.BroadcastMessagingPort;
import com.growthos.shared.audit.AuditService;
import com.growthos.shared.web.ConflictException;
import com.growthos.shared.web.ResourceNotFoundException;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class CampaignScheduler {

    private static final int DEFAULT_MAX_ATTEMPTS = 3;

    private final BroadcastCampaignRepository campaignRepository;
    private final BroadcastRecipientRepository recipientRepository;
    private final DispatchJobRepository jobRepository;
    private final AudienceSegmentService segmentService;
    private final BroadcastMessagingPort messagingPort;
    private final TenantAuthorizationService tenantAuth;
    private final AuditService auditService;

    CampaignScheduler(
            BroadcastCampaignRepository campaignRepository,
            BroadcastRecipientRepository recipientRepository,
            DispatchJobRepository jobRepository,
            AudienceSegmentService segmentService,
            BroadcastMessagingPort messagingPort,
            TenantAuthorizationService tenantAuth,
            AuditService auditService
    ) {
        this.campaignRepository = campaignRepository;
        this.recipientRepository = recipientRepository;
        this.jobRepository = jobRepository;
        this.segmentService = segmentService;
        this.messagingPort = messagingPort;
        this.tenantAuth = tenantAuth;
        this.auditService = auditService;
    }

    @Transactional
    public BroadcastDtos.CampaignResponse schedule(AuthenticatedUser actor, UUID tenantId, UUID campaignId, Instant scheduledAt) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        BroadcastCampaignEntity campaign = campaignRepository.findByTenantIdAndId(tenantId, campaignId)
                .orElseThrow(() -> new ResourceNotFoundException("Broadcast campaign not found."));

        if (!"APPROVED".equals(campaign.getStatus()) || campaign.getApprovalSnapshotSha256() == null) {
            throw new ConflictException("Campaign must be APPROVED with an intact snapshot before scheduling.");
        }

        BroadcastMessagingPort.TemplateInfo template = messagingPort.findTemplate(tenantId, campaign.getTemplateId())
                .orElseThrow(() -> new ResourceNotFoundException("Message template not found."));
        if (!"APPROVED".equalsIgnoreCase(template.approvalStatus())) {
            throw new ConflictException("Selected message template is no longer APPROVED.");
        }

        Instant now = Instant.now();
        Instant runAt = scheduledAt == null ? now : scheduledAt;

        ConsentEligibilityService.EligibilityReport report = segmentService.resolveEligibility(tenantId, campaign.getSegmentId());
        long unitCost = Math.max(0L, template.estimatedUnitCostMinor());

        int enqueued = 0;
        int skippedLimit = 0;
        long cumulativeCost = 0L;

        // Materialize recipient snapshots & durable dispatch jobs idempotently.
        for (CrmAudiencePort.AudienceCandidate candidate : report.eligible()) {
            String idemKey = "broadcast:" + campaignId + ":" + candidate.customerId();
            if (jobRepository.findByTenantIdAndIdempotencyKey(tenantId, idemKey).isPresent()) {
                continue;
            }
            if (enqueued >= campaign.getMaxRecipients() || (cumulativeCost + unitCost) > campaign.getSpendingLimitMinor()) {
                recipientRepository.save(new BroadcastRecipientEntity(
                        UUID.randomUUID(), tenantId, campaignId, candidate.customerId(),
                        candidate.phone(), candidate.fullName(), "SKIPPED_LIMIT_EXCEEDED",
                        enqueued >= campaign.getMaxRecipients() ? "MAX_RECIPIENTS_EXCEEDED" : "SPENDING_LIMIT_EXCEEDED",
                        idemKey, 0L, now
                ));
                skippedLimit++;
                continue;
            }

            BroadcastRecipientEntity recipient = recipientRepository.save(new BroadcastRecipientEntity(
                    UUID.randomUUID(), tenantId, campaignId, candidate.customerId(),
                    candidate.phone(), candidate.fullName(), "QUEUED",
                    null, idemKey, unitCost, now
            ));
            jobRepository.save(new DispatchJobEntity(
                    UUID.randomUUID(), tenantId, campaignId, recipient.getId(),
                    idemKey, DEFAULT_MAX_ATTEMPTS, runAt, now
            ));
            enqueued++;
            cumulativeCost += unitCost;
        }

        // Record excluded preview entries so analytics stay transparent.
        for (BroadcastDtos.RecipientPreviewRow row : report.allRows()) {
            if (row.eligible()) {
                continue;
            }
            String idemKey = "broadcast:" + campaignId + ":" + row.customerId();
            boolean exists = recipientRepository.findByTenantIdAndCampaignIdOrderByCreatedAtAsc(tenantId, campaignId).stream()
                    .anyMatch(r -> r.getIdempotencyKey().equals(idemKey));
            if (exists) {
                continue;
            }
            String status = "NO_PHONE".equals(row.exclusionReason()) ? "SKIPPED_NO_PHONE" : "SKIPPED_CONSENT_WITHDRAWN";
            recipientRepository.save(new BroadcastRecipientEntity(
                    UUID.randomUUID(), tenantId, campaignId, row.customerId(),
                    row.phone(), row.customerName(), status, row.exclusionReason(), idemKey, 0L, now
            ));
        }

        campaign.updateEstimates(enqueued, cumulativeCost, now);
        campaign.markScheduled(runAt, now);
        campaignRepository.save(campaign);

        auditService.record(tenantId, "USER", actor.userId().toString(), "BROADCAST_SCHEDULED",
                "BROADCAST_CAMPAIGN", campaignId.toString(),
                Map.of("scheduledAt", runAt.toString(), "enqueued", enqueued, "skippedLimit", skippedLimit));
        return BroadcastCampaignService.toResponse(campaign);
    }
}
