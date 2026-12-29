package com.growthos.campaign.internal;

import com.growthos.crm.api.CrmAudiencePort;
import com.growthos.messaging.api.BroadcastMessagingPort;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class ConsentEligibilityService {

    public record EligibilityReport(
            List<CrmAudiencePort.AudienceCandidate> eligible,
            List<BroadcastDtos.RecipientPreviewRow> allRows,
            int excludedNoConsent,
            int excludedNoPhone,
            int excludedArchived
    ) {}

    private final BroadcastMessagingPort messagingPort;

    ConsentEligibilityService(BroadcastMessagingPort messagingPort) {
        this.messagingPort = messagingPort;
    }

    public boolean hasMarketingConsent(UUID tenantId, UUID customerId) {
        return messagingPort.hasActiveMarketingConsent(tenantId, customerId, "WHATSAPP");
    }

    EligibilityReport evaluate(UUID tenantId, List<CrmAudiencePort.AudienceCandidate> candidates) {
        Set<UUID> seen = new LinkedHashSet<>();
        List<CrmAudiencePort.AudienceCandidate> eligible = new ArrayList<>();
        List<BroadcastDtos.RecipientPreviewRow> rows = new ArrayList<>();
        int noConsent = 0;
        int noPhone = 0;
        int archived = 0;

        for (CrmAudiencePort.AudienceCandidate c : candidates) {
            if (!seen.add(c.customerId())) {
                continue; // Deduplicate
            }
            if (!"ACTIVE".equalsIgnoreCase(c.status())) {
                archived++;
                rows.add(new BroadcastDtos.RecipientPreviewRow(c.customerId(), c.fullName(), c.phone(), false, "ARCHIVED"));
                continue;
            }
            if (c.phone() == null || c.phone().isBlank()) {
                noPhone++;
                rows.add(new BroadcastDtos.RecipientPreviewRow(c.customerId(), c.fullName(), null, false, "NO_PHONE"));
                continue;
            }
            if (!hasMarketingConsent(tenantId, c.customerId())) {
                noConsent++;
                rows.add(new BroadcastDtos.RecipientPreviewRow(c.customerId(), c.fullName(), c.phone(), false, "NO_MARKETING_CONSENT"));
                continue;
            }
            eligible.add(c);
            rows.add(new BroadcastDtos.RecipientPreviewRow(c.customerId(), c.fullName(), c.phone(), true, null));
        }

        return new EligibilityReport(eligible, rows, noConsent, noPhone, archived);
    }
}
