package com.growthos.campaign.api;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public interface BroadcastAnalyticsPort {

    BroadcastMetrics summarize(UUID tenantId, Instant from, Instant to);

    record BroadcastMetrics(
            long totalCampaigns,
            long scheduledCampaigns,
            long completedCampaigns,
            long eligibleRecipients,
            long sentMessages,
            long deliveredMessages,
            long failedMessages,
            long suppressedRecipients,
            Map<String, Long> estimatedCostMinorByCurrency
    ) {}
}
