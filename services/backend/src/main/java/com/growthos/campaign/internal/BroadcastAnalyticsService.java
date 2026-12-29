package com.growthos.campaign.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.shared.web.ResourceNotFoundException;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class BroadcastAnalyticsService {

    private final BroadcastCampaignRepository campaignRepository;
    private final BroadcastRecipientRepository recipientRepository;
    private final DeadLetterJobRepository deadLetterRepository;
    private final TenantAuthorizationService tenantAuth;

    BroadcastAnalyticsService(
            BroadcastCampaignRepository campaignRepository,
            BroadcastRecipientRepository recipientRepository,
            DeadLetterJobRepository deadLetterRepository,
            TenantAuthorizationService tenantAuth
    ) {
        this.campaignRepository = campaignRepository;
        this.recipientRepository = recipientRepository;
        this.deadLetterRepository = deadLetterRepository;
        this.tenantAuth = tenantAuth;
    }

    @Transactional(readOnly = true)
    public BroadcastDtos.AnalyticsResponse summarize(AuthenticatedUser actor, UUID tenantId, UUID campaignId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        BroadcastCampaignEntity c = campaignRepository.findByTenantIdAndId(tenantId, campaignId)
                .orElseThrow(() -> new ResourceNotFoundException("Broadcast campaign not found."));

        List<BroadcastRecipientEntity> recipients = recipientRepository.findByTenantIdAndCampaignIdOrderByCreatedAtAsc(tenantId, campaignId);
        long queued = 0, sent = 0, delivered = 0, read = 0, failed = 0;
        long skippedConsent = 0, skippedNoPhone = 0, skippedLimit = 0, pendingRecon = 0;
        long committedCost = 0L;

        for (BroadcastRecipientEntity r : recipients) {
            switch (r.getStatus()) {
                case "QUEUED" -> queued++;
                case "SENT" -> { sent++; committedCost += r.getEstimatedCostMinor(); }
                case "DELIVERED" -> { delivered++; committedCost += r.getEstimatedCostMinor(); }
                case "READ" -> { read++; committedCost += r.getEstimatedCostMinor(); }
                case "FAILED", "DEAD_LETTER" -> failed++;
                case "SKIPPED_CONSENT_WITHDRAWN" -> skippedConsent++;
                case "SKIPPED_NO_PHONE" -> skippedNoPhone++;
                case "SKIPPED_LIMIT_EXCEEDED" -> skippedLimit++;
                case "PENDING_RECONCILIATION" -> pendingRecon++;
                default -> { /* noop */ }
            }
        }
        long dlqCount = deadLetterRepository.countByTenantIdAndCampaignId(tenantId, campaignId);

        return new BroadcastDtos.AnalyticsResponse(
                c.getId(), c.getStatus(), recipients.size(), queued, sent, delivered, read, failed,
                skippedConsent, skippedNoPhone, skippedLimit, pendingRecon, dlqCount,
                c.getEstimatedCostMinor(), committedCost, c.getCurrency().trim()
        );
    }
}
