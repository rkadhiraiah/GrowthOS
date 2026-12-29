package com.growthos.agent.api;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public interface AgentAnalyticsPort {

    AgentMetrics summarize(UUID tenantId, Instant from, Instant to);

    record AgentMetrics(
            long totalExecutions,
            long successfulExecutions,
            long failedExecutions,
            long pendingApprovals,
            long approvedActions,
            long rejectedActions,
            long toolCalls,
            long totalTokens,
            Map<String, Long> estimatedCostMicrosByCurrency
    ) {}
}
