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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class CampaignApprovalService {

    private static final Duration DEFAULT_TTL = Duration.ofHours(24);

    private final BroadcastCampaignRepository campaignRepository;
    private final BroadcastApprovalRepository approvalRepository;
    private final AudienceSegmentService segmentService;
    private final BroadcastMessagingPort messagingPort;
    private final TenantAuthorizationService tenantAuth;
    private final AuditService auditService;

    CampaignApprovalService(
            BroadcastCampaignRepository campaignRepository,
            BroadcastApprovalRepository approvalRepository,
            AudienceSegmentService segmentService,
            BroadcastMessagingPort messagingPort,
            TenantAuthorizationService tenantAuth,
            AuditService auditService
    ) {
        this.campaignRepository = campaignRepository;
        this.approvalRepository = approvalRepository;
        this.segmentService = segmentService;
        this.messagingPort = messagingPort;
        this.tenantAuth = tenantAuth;
        this.auditService = auditService;
    }

    @Transactional
    public BroadcastDtos.ApprovalResponse submitForApproval(AuthenticatedUser actor, UUID tenantId, UUID campaignId) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        BroadcastCampaignEntity campaign = campaignRepository.findByTenantIdAndId(tenantId, campaignId)
                .orElseThrow(() -> new ResourceNotFoundException("Broadcast campaign not found."));

        if (!"DRAFT".equals(campaign.getStatus()) && !"REJECTED".equals(campaign.getStatus())) {
            throw new ConflictException("Only DRAFT or REJECTED campaigns can be submitted for approval.");
        }

        BroadcastMessagingPort.ChannelInfo channel = messagingPort.findChannel(tenantId, campaign.getChannelConnectionId())
                .orElseThrow(() -> new ResourceNotFoundException("WhatsApp channel connection not found."));
        if (!"ACTIVE".equals(channel.status())) {
            throw new ConflictException("Selected WhatsApp channel is not ACTIVE.");
        }

        BroadcastMessagingPort.TemplateInfo template = messagingPort.findTemplate(tenantId, campaign.getTemplateId())
                .orElseThrow(() -> new ResourceNotFoundException("Message template not found."));
        if (!"APPROVED".equalsIgnoreCase(template.approvalStatus())) {
            throw new ConflictException("Only APPROVED templates may be used in broadcast campaigns.");
        }

        ConsentEligibilityService.EligibilityReport report = segmentService.resolveEligibility(tenantId, campaign.getSegmentId());
        int eligibleCount = report.eligible().size();
        if (eligibleCount == 0) {
            throw new ConflictException("Cannot submit campaign: 0 eligible consented recipients matched.");
        }
        if (eligibleCount > campaign.getMaxRecipients()) {
            throw new ConflictException("Eligible recipient count (" + eligibleCount + ") exceeds maxRecipients limit (" + campaign.getMaxRecipients() + ").");
        }

        long estimatedCost = (long) eligibleCount * Math.max(0L, template.estimatedUnitCostMinor());
        if (estimatedCost > campaign.getSpendingLimitMinor()) {
            throw new ConflictException("Estimated campaign cost (" + estimatedCost + ") exceeds spending limit (" + campaign.getSpendingLimitMinor() + ").");
        }

        Instant now = Instant.now();
        campaign.updateEstimates(eligibleCount, estimatedCost, now);

        // Invalidate any prior pending approvals before creating a fresh immutable snapshot.
        invalidateOpenApprovals(tenantId, campaignId, now);

        Map<String, Object> snapshot = buildSnapshot(campaign, channel, template, eligibleCount, estimatedCost);
        String snapshotHash = CampaignCanonicalHasher.sha256OfSnapshot(snapshot);

        BroadcastApprovalEntity approval = approvalRepository.save(new BroadcastApprovalEntity(
                UUID.randomUUID(), tenantId, campaignId, snapshot, snapshotHash,
                actor.userId(), now.plus(DEFAULT_TTL), now
        ));
        campaign.submitForApproval(now);
        campaignRepository.save(campaign);

        auditService.record(tenantId, "USER", actor.userId().toString(), "BROADCAST_SUBMITTED_FOR_APPROVAL",
                "BROADCAST_CAMPAIGN", campaignId.toString(),
                Map.of("approvalId", approval.getId().toString(), "snapshotSha256", snapshotHash,
                        "eligibleRecipients", eligibleCount, "estimatedCostMinor", estimatedCost));
        return toResponse(approval);
    }

    @Transactional
    public BroadcastDtos.ApprovalResponse decide(
            AuthenticatedUser actor, UUID tenantId, UUID campaignId, UUID approvalId,
            boolean approve, String note
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        BroadcastCampaignEntity campaign = campaignRepository.findByTenantIdAndId(tenantId, campaignId)
                .orElseThrow(() -> new ResourceNotFoundException("Broadcast campaign not found."));
        BroadcastApprovalEntity approval = approvalRepository.findByTenantIdAndIdForUpdate(tenantId, approvalId)
                .filter(a -> a.getCampaignId().equals(campaignId))
                .orElseThrow(() -> new ResourceNotFoundException("Campaign approval not found."));

        Instant now = Instant.now();
        if (!"PENDING".equals(approval.getStatus())) {
            auditService.recordSecurityEvent(tenantId, "USER", actor.userId().toString(),
                    "BROADCAST_APPROVAL_REPLAY_BLOCKED", "BROADCAST_APPROVAL", approvalId.toString(),
                    Map.of("currentStatus", approval.getStatus()));
            throw new ConflictException("Approval decision already finalized with status: " + approval.getStatus());
        }
        if (approval.getExpiresAt().isBefore(now)) {
            approval.expire();
            approvalRepository.save(approval);
            campaign.markRejected(now);
            campaignRepository.save(campaign);
            throw new ConflictException("Approval request has expired.");
        }

        if (approve) {
            // Verify current campaign snapshot still matches the approval hash (integrity check).
            BroadcastMessagingPort.ChannelInfo channel = messagingPort.findChannel(tenantId, campaign.getChannelConnectionId())
                    .orElseThrow(() -> new ConflictException("WhatsApp channel no longer exists."));
            BroadcastMessagingPort.TemplateInfo template = messagingPort.findTemplate(tenantId, campaign.getTemplateId())
                    .orElseThrow(() -> new ConflictException("Message template no longer exists."));
            if (!"APPROVED".equalsIgnoreCase(template.approvalStatus())) {
                throw new ConflictException("Template is no longer APPROVED.");
            }
            Map<String, Object> currentSnapshot = buildSnapshot(
                    campaign, channel, template,
                    campaign.getEstimatedRecipientCount(), campaign.getEstimatedCostMinor()
            );
            String currentHash = CampaignCanonicalHasher.sha256OfSnapshot(currentSnapshot);
            if (!currentHash.equals(approval.getSnapshotSha256().trim())) {
                approval.invalidate(now);
                approvalRepository.save(approval);
                auditService.recordSecurityEvent(tenantId, "USER", actor.userId().toString(),
                        "BROADCAST_APPROVAL_HASH_MISMATCH", "BROADCAST_APPROVAL", approvalId.toString(),
                        Map.of("expected", approval.getSnapshotSha256().trim(), "actual", currentHash));
                throw new ConflictException("Campaign changed after submission; approval invalidated.");
            }

            approval.approve(actor.userId(), note, now);
            campaign.markApproved(currentHash, now);
            auditService.record(tenantId, "USER", actor.userId().toString(), "BROADCAST_APPROVED",
                    "BROADCAST_CAMPAIGN", campaignId.toString(),
                    Map.of("approvalId", approvalId.toString(), "snapshotSha256", currentHash));
        } else {
            approval.reject(actor.userId(), note, now);
            campaign.markRejected(now);
            auditService.record(tenantId, "USER", actor.userId().toString(), "BROADCAST_REJECTED",
                    "BROADCAST_CAMPAIGN", campaignId.toString(),
                    Map.of("approvalId", approvalId.toString()));
        }

        approvalRepository.save(approval);
        campaignRepository.save(campaign);
        return toResponse(approval);
    }

    @Transactional
    void invalidateOpenApprovals(UUID tenantId, UUID campaignId, Instant now) {
        for (BroadcastApprovalEntity existing : approvalRepository.findByTenantIdAndCampaignIdOrderByCreatedAtDesc(tenantId, campaignId)) {
            if ("PENDING".equals(existing.getStatus()) || "APPROVED".equals(existing.getStatus())) {
                existing.invalidate(now);
                approvalRepository.save(existing);
            }
        }
    }

    @Transactional(readOnly = true)
    public List<BroadcastDtos.ApprovalResponse> listForTenant(AuthenticatedUser actor, UUID tenantId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        return approvalRepository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<BroadcastDtos.ApprovalResponse> listForCampaign(AuthenticatedUser actor, UUID tenantId, UUID campaignId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        return approvalRepository.findByTenantIdAndCampaignIdOrderByCreatedAtDesc(tenantId, campaignId).stream()
                .map(this::toResponse).toList();
    }

    private Map<String, Object> buildSnapshot(
            BroadcastCampaignEntity c,
            BroadcastMessagingPort.ChannelInfo channel,
            BroadcastMessagingPort.TemplateInfo template,
            int eligibleCount,
            long estimatedCostMinor
    ) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("campaignId", c.getId().toString());
        snap.put("segmentId", c.getSegmentId() == null ? "" : c.getSegmentId().toString());
        snap.put("channelConnectionId", channel.id().toString());
        snap.put("channelProvider", channel.provider());
        snap.put("templateId", template.id().toString());
        snap.put("templateName", template.templateName());
        snap.put("templateLanguage", template.language());
        snap.put("templateParams", c.getTemplateParamsJson() == null ? Map.of() : c.getTemplateParamsJson());
        snap.put("maxRecipients", c.getMaxRecipients());
        snap.put("rateLimitPerMinute", c.getRateLimitPerMinute());
        snap.put("spendingLimitMinor", c.getSpendingLimitMinor());
        snap.put("estimatedRecipientCount", eligibleCount);
        snap.put("estimatedCostMinor", estimatedCostMinor);
        snap.put("currency", c.getCurrency().trim());
        snap.put("scheduledAt", c.getScheduledAt() == null ? "" : c.getScheduledAt().toString());
        return snap;
    }

    private BroadcastDtos.ApprovalResponse toResponse(BroadcastApprovalEntity a) {
        return new BroadcastDtos.ApprovalResponse(
                a.getId(), a.getCampaignId(), a.getSnapshotJson(), a.getSnapshotSha256().trim(),
                a.getStatus(), a.getRequestedBy(), a.getDecidedBy(), a.getDecisionNote(),
                a.getExpiresAt(), a.getDecidedAt(), a.getCreatedAt()
        );
    }
}
