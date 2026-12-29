package com.growthos.ads.api;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Controlled advertising tool interface for future Agentic AI callers.
 * Agents may read metrics, analyze performance, prepare drafts, or recommend budget adjustments.
 * Agents MUST NOT activate paid campaigns or modify live spend autonomously.
 */
public interface AdsAgentPort {

    List<CampaignMetricView> readCampaignMetrics(UUID tenantId);

    DraftResult prepareCampaignDraft(
            UUID tenantId, UUID actorUserId, UUID adAccountId,
            String name, String objective, long budgetMinor, String currency,
            String creativeHeadline, String creativeBody
    );

    BudgetRecommendation recommendBudgetAdjustment(UUID tenantId, UUID campaignId);

    record CampaignMetricView(
            UUID campaignId, String name, String status, String currency,
            long impressions, long clicks, long spendMinor, long attributedLeads,
            long attributedBookings, long attributedRevenueMinor, Double roas
    ) {}

    record DraftResult(UUID campaignId, String status, String message) {}

    record BudgetRecommendation(
            UUID campaignId, String action, long currentBudgetMinor, long suggestedBudgetMinor,
            String currency, String rationale, boolean requiresHumanApproval
    ) {}
}
