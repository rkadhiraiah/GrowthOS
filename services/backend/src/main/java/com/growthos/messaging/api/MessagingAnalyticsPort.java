package com.growthos.messaging.api;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public interface MessagingAnalyticsPort {

    MessagingMetrics summarize(UUID tenantId, Instant from, Instant to);

    record MessagingMetrics(
            long totalConversations,
            long openConversations,
            long inboundMessages,
            long outboundMessages,
            long deliveredMessages,
            long failedMessages,
            long suppressedContacts,
            Map<String, Long> estimatedCostMinorByCurrency
    ) {}
}
