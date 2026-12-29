package com.growthos.campaign.internal;

import com.growthos.campaign.api.BroadcastAgentPort;
import com.growthos.messaging.api.BroadcastMessagingPort;
import com.growthos.shared.audit.AuditService;
import com.growthos.shared.web.ConflictException;
import com.growthos.shared.web.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
class DefaultBroadcastAgentPort implements BroadcastAgentPort {

    private final BroadcastCampaignRepository campaignRepository;
    private final BroadcastMessagingPort messagingPort;
    private final AuditService auditService;

    DefaultBroadcastAgentPort(
            BroadcastCampaignRepository campaignRepository,
            BroadcastMessagingPort messagingPort,
            AuditService auditService
    ) {
        this.campaignRepository = campaignRepository;
        this.messagingPort = messagingPort;
        this.auditService = auditService;
    }

    @Override
    @Transactional
    public PreparedDraft prepareCampaignDraft(
            UUID tenantId, UUID actorUserId, String name, UUID segmentId,
            UUID channelConnectionId, UUID templateId, Map<String, Object> templateParams
    ) {
        messagingPort.findChannel(tenantId, channelConnectionId)
                .orElseThrow(() -> new ResourceNotFoundException("Channel not found in tenant."));
        BroadcastMessagingPort.TemplateInfo template = messagingPort.findTemplate(tenantId, templateId)
                .orElseThrow(() -> new ResourceNotFoundException("Template not found in tenant."));
        if (!"APPROVED".equalsIgnoreCase(template.approvalStatus())) {
            throw new ConflictException("Only APPROVED templates may be used in drafts.");
        }

        // Draft only — requires explicit human approval and scheduling before any dispatch.
        BroadcastCampaignEntity saved = campaignRepository.save(new BroadcastCampaignEntity(
                UUID.randomUUID(), tenantId, name.trim(), "Prepared via automation/agent port (DRAFT only).",
                segmentId, channelConnectionId, templateId, templateParams,
                500, 60, 100000L, template.currency(), null, actorUserId, Instant.now()
        ));
        auditService.record(tenantId, "SYSTEM", actorUserId.toString(), "BROADCAST_DRAFT_PREPARED_BY_PORT",
                "BROADCAST_CAMPAIGN", saved.getId().toString(), Map.of("name", saved.getName(), "status", "DRAFT"));
        return new PreparedDraft(saved.getId(), saved.getStatus(), "Draft created; explicit manager approval required before scheduling.");
    }
}
