package com.growthos.campaign.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.messaging.api.BroadcastMessagingPort;
import com.growthos.shared.audit.AuditService;
import com.growthos.shared.web.ConflictException;
import com.growthos.shared.web.ResourceNotFoundException;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class BroadcastCampaignService {

    private final BroadcastCampaignRepository campaignRepository;
    private final BroadcastRecipientRepository recipientRepository;
    private final AudienceSegmentService segmentService;
    private final CampaignApprovalService approvalService;
    private final DispatchJobService dispatchJobService;
    private final BroadcastMessagingPort messagingPort;
    private final TenantAuthorizationService tenantAuth;
    private final AuditService auditService;

    BroadcastCampaignService(
            BroadcastCampaignRepository campaignRepository,
            BroadcastRecipientRepository recipientRepository,
            AudienceSegmentService segmentService,
            CampaignApprovalService approvalService,
            DispatchJobService dispatchJobService,
            BroadcastMessagingPort messagingPort,
            TenantAuthorizationService tenantAuth,
            AuditService auditService
    ) {
        this.campaignRepository = campaignRepository;
        this.recipientRepository = recipientRepository;
        this.segmentService = segmentService;
        this.approvalService = approvalService;
        this.dispatchJobService = dispatchJobService;
        this.messagingPort = messagingPort;
        this.tenantAuth = tenantAuth;
        this.auditService = auditService;
    }

    @Transactional
    public BroadcastDtos.CampaignResponse createDraft(
            AuthenticatedUser actor, UUID tenantId, String name, String description,
            UUID segmentId, UUID channelConnectionId, UUID templateId,
            Map<String, Object> templateParams, Integer maxRecipients,
            Integer rateLimitPerMinute, Long spendingLimitMinor, String currency, Instant scheduledAt
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        messagingPort.findChannel(tenantId, channelConnectionId)
                .orElseThrow(() -> new ResourceNotFoundException("WhatsApp channel connection not found."));
        BroadcastMessagingPort.TemplateInfo template = messagingPort.findTemplate(tenantId, templateId)
                .orElseThrow(() -> new ResourceNotFoundException("Message template not found."));
        if (!"APPROVED".equalsIgnoreCase(template.approvalStatus())) {
            throw new ConflictException("Only APPROVED templates can be selected for broadcast campaigns.");
        }

        if (segmentId != null) {
            // Validates segment belongs to the same tenant.
            segmentService.resolveEligibility(tenantId, segmentId);
        }

        int maxRec = maxRecipients == null ? 500 : Math.max(1, maxRecipients);
        int rateLimit = rateLimitPerMinute == null ? 60 : Math.max(1, rateLimitPerMinute);
        long spendLimit = spendingLimitMinor == null ? 100000L : Math.max(0L, spendingLimitMinor);
        String curr = (currency == null || currency.isBlank()) ? template.currency() : currency.trim().toUpperCase(Locale.ROOT);

        Instant now = Instant.now();
        BroadcastCampaignEntity entity = campaignRepository.save(new BroadcastCampaignEntity(
                UUID.randomUUID(), tenantId, name.trim(),
                (description == null || description.isBlank()) ? null : description.trim(),
                segmentId, channelConnectionId, templateId, templateParams,
                maxRec, rateLimit, spendLimit, curr, scheduledAt, actor.userId(), now
        ));
        auditService.record(tenantId, "USER", actor.userId().toString(), "BROADCAST_CREATED",
                "BROADCAST_CAMPAIGN", entity.getId().toString(), Map.of("name", entity.getName(), "status", entity.getStatus()));
        return toResponse(entity);
    }

    @Transactional(readOnly = true)
    public List<BroadcastDtos.CampaignResponse> list(AuthenticatedUser actor, UUID tenantId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        return campaignRepository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(BroadcastCampaignService::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public BroadcastDtos.CampaignResponse get(AuthenticatedUser actor, UUID tenantId, UUID campaignId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        return toResponse(load(tenantId, campaignId));
    }

    @Transactional
    public BroadcastDtos.CampaignResponse update(
            AuthenticatedUser actor, UUID tenantId, UUID campaignId,
            String name, String description, UUID segmentId, UUID templateId,
            Map<String, Object> templateParams, Integer maxRecipients,
            Integer rateLimitPerMinute, Long spendingLimitMinor, Instant scheduledAt
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        BroadcastCampaignEntity entity = load(tenantId, campaignId);
        if (!List.of("DRAFT", "REJECTED", "PENDING_APPROVAL", "APPROVED").contains(entity.getStatus())) {
            throw new ConflictException("Campaign cannot be edited in status: " + entity.getStatus());
        }
        if (templateId != null) {
            BroadcastMessagingPort.TemplateInfo template = messagingPort.findTemplate(tenantId, templateId)
                    .orElseThrow(() -> new ResourceNotFoundException("Message template not found."));
            if (!"APPROVED".equalsIgnoreCase(template.approvalStatus())) {
                throw new ConflictException("Only APPROVED templates may be used.");
            }
        }
        if (segmentId != null) {
            segmentService.resolveEligibility(tenantId, segmentId);
        }

        Instant now = Instant.now();
        boolean invalidated = entity.updateDraftOrInvalidateApproval(
                name == null ? null : name.trim(),
                description == null ? null : description.trim(),
                segmentId, templateId, templateParams,
                maxRecipients, rateLimitPerMinute, spendingLimitMinor, scheduledAt, now
        );
        campaignRepository.save(entity);

        if (invalidated) {
            approvalService.invalidateOpenApprovals(tenantId, campaignId, now);
            auditService.record(tenantId, "USER", actor.userId().toString(), "BROADCAST_APPROVAL_INVALIDATED_ON_EDIT",
                    "BROADCAST_CAMPAIGN", campaignId.toString(), Map.of("newStatus", entity.getStatus()));
        } else {
            auditService.record(tenantId, "USER", actor.userId().toString(), "BROADCAST_UPDATED",
                    "BROADCAST_CAMPAIGN", campaignId.toString(), Map.of("status", entity.getStatus()));
        }
        return toResponse(entity);
    }

    @Transactional
    public BroadcastDtos.AudiencePreviewResponse preview(AuthenticatedUser actor, UUID tenantId, UUID campaignId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        BroadcastCampaignEntity entity = load(tenantId, campaignId);
        BroadcastMessagingPort.TemplateInfo template = messagingPort.findTemplate(tenantId, entity.getTemplateId())
                .orElseThrow(() -> new ResourceNotFoundException("Message template not found."));

        ConsentEligibilityService.EligibilityReport report = segmentService.resolveEligibility(tenantId, entity.getSegmentId());
        long estCost = (long) report.eligible().size() * Math.max(0L, template.estimatedUnitCostMinor());

        // Persist fresh preview estimates on draft campaigns.
        if ("DRAFT".equals(entity.getStatus()) || "REJECTED".equals(entity.getStatus())) {
            entity.updateEstimates(report.eligible().size(), estCost, Instant.now());
            campaignRepository.save(entity);
        }

        return new BroadcastDtos.AudiencePreviewResponse(
                report.allRows().size(),
                report.eligible().size(),
                report.excludedNoConsent(),
                report.excludedNoPhone(),
                report.excludedArchived(),
                estCost,
                entity.getCurrency().trim(),
                report.allRows().stream().limit(50).toList()
        );
    }

    @Transactional
    public BroadcastDtos.CampaignResponse pause(AuthenticatedUser actor, UUID tenantId, UUID campaignId) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        BroadcastCampaignEntity entity = load(tenantId, campaignId);
        if (!"SCHEDULED".equals(entity.getStatus()) && !"RUNNING".equals(entity.getStatus())) {
            throw new ConflictException("Only SCHEDULED or RUNNING campaigns can be paused.");
        }
        entity.markPaused(Instant.now());
        campaignRepository.save(entity);
        auditService.record(tenantId, "USER", actor.userId().toString(), "BROADCAST_PAUSED",
                "BROADCAST_CAMPAIGN", campaignId.toString(), Map.of());
        return toResponse(entity);
    }

    @Transactional
    public BroadcastDtos.CampaignResponse resume(AuthenticatedUser actor, UUID tenantId, UUID campaignId) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        BroadcastCampaignEntity entity = load(tenantId, campaignId);
        if (!"PAUSED".equals(entity.getStatus())) {
            throw new ConflictException("Only PAUSED campaigns can be resumed.");
        }
        entity.markScheduled(entity.getScheduledAt() == null ? Instant.now() : entity.getScheduledAt(), Instant.now());
        campaignRepository.save(entity);
        auditService.record(tenantId, "USER", actor.userId().toString(), "BROADCAST_RESUMED",
                "BROADCAST_CAMPAIGN", campaignId.toString(), Map.of());
        return toResponse(entity);
    }

    @Transactional
    public BroadcastDtos.CampaignResponse cancel(AuthenticatedUser actor, UUID tenantId, UUID campaignId) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        BroadcastCampaignEntity entity = load(tenantId, campaignId);
        if (List.of("COMPLETED", "CANCELLED").contains(entity.getStatus())) {
            throw new ConflictException("Campaign is already in terminal status: " + entity.getStatus());
        }
        Instant now = Instant.now();
        entity.markCancelled(now);
        campaignRepository.save(entity);
        dispatchJobService.cancelPendingForCampaign(tenantId, campaignId);
        approvalService.invalidateOpenApprovals(tenantId, campaignId, now);
        auditService.record(tenantId, "USER", actor.userId().toString(), "BROADCAST_CANCELLED",
                "BROADCAST_CAMPAIGN", campaignId.toString(), Map.of());
        return toResponse(entity);
    }

    @Transactional(readOnly = true)
    public List<BroadcastDtos.RecipientResponse> listRecipients(AuthenticatedUser actor, UUID tenantId, UUID campaignId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        load(tenantId, campaignId);
        return recipientRepository.findByTenantIdAndCampaignIdOrderByCreatedAtAsc(tenantId, campaignId).stream()
                .map(r -> new BroadcastDtos.RecipientResponse(
                        r.getId(), r.getCustomerId(), r.getCustomerName(), r.getPhoneNormalized(),
                        r.getStatus(), r.getSkipReason(), r.getIdempotencyKey(),
                        r.getMessageId(), r.getProviderMessageId(), r.getEstimatedCostMinor(), r.getDispatchedAt()
                )).toList();
    }

    BroadcastCampaignEntity load(UUID tenantId, UUID campaignId) {
        return campaignRepository.findByTenantIdAndId(tenantId, campaignId)
                .orElseThrow(() -> new ResourceNotFoundException("Broadcast campaign not found."));
    }

    static BroadcastDtos.CampaignResponse toResponse(BroadcastCampaignEntity c) {
        return new BroadcastDtos.CampaignResponse(
                c.getId(), c.getName(), c.getDescription(), c.getSegmentId(),
                c.getChannelConnectionId(), c.getTemplateId(), c.getTemplateParamsJson(),
                c.getStatus(), c.getMaxRecipients(), c.getRateLimitPerMinute(),
                c.getSpendingLimitMinor(), c.getEstimatedRecipientCount(), c.getEstimatedCostMinor(),
                c.getCurrency().trim(), c.getScheduledAt(),
                c.getApprovalSnapshotSha256() == null ? null : c.getApprovalSnapshotSha256().trim(),
                c.getApprovedAt(), c.getStartedAt(), c.getCompletedAt(), c.getCreatedAt()
        );
    }
}
