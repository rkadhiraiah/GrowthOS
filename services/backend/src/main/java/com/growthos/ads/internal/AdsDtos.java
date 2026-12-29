package com.growthos.ads.internal;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class AdsDtos {

    private AdsDtos() {}

    public record ConnectionResponse(
            UUID id, String connectionKey, String provider, String displayName,
            String businessId, String apiVersion, boolean hasAccessToken, boolean hasAppSecret,
            boolean mockMode, String status, Instant createdAt
    ) {}

    public record AdAccountResponse(
            UUID id, UUID connectionId, String providerAccountId, String accountName,
            String currency, String timezone, String status, long dailySpendCapMinor,
            Instant lastSyncedAt, Instant createdAt
    ) {}

    public record CampaignResponse(
            UUID id, UUID adAccountId, String providerCampaignId, String name,
            String objective, String status, String budgetType, long budgetMinor,
            String currency, Map<String, Object> audienceJson, List<String> placementsJson,
            String creativeHeadline, String creativeBody, String creativeCta,
            String destinationUrl, Instant startAt, Instant endAt,
            String approvalSnapshotSha256, Instant approvedAt, Instant activatedAt,
            Instant createdAt
    ) {}

    public record ApprovalResponse(
            UUID id, UUID campaignId, String actionType, Map<String, Object> snapshotJson,
            String snapshotSha256, String status, UUID requestedBy, UUID decidedBy,
            String decisionNote, Instant expiresAt, Instant decidedAt, Instant createdAt
    ) {}

    public record SyncJobResponse(
            UUID id, UUID connectionId, String idempotencyKey, String status,
            int accountsSynced, int campaignsSynced, int insightsSynced,
            String errorMessage, Instant startedAt, Instant completedAt
    ) {}

    public record InsightResponse(
            UUID id, UUID campaignId, LocalDate metricDate, long impressions, long clicks,
            long spendMinor, String currency, long providerLeads, String sourceKind, Instant syncedAt
    ) {}

    public record LeadAttributionResponse(
            UUID id, UUID leadId, UUID customerId, UUID campaignId, String campaignName,
            String providerAdId, String leadFormId, String referralSource,
            String utmSource, String utmMedium, String utmCampaign, String ctwaClid,
            String attributionConfidence, Instant attributedAt
    ) {}

    public record ConversionEventResponse(
            UUID id, UUID campaignId, UUID leadAttributionId, UUID customerId, UUID bookingId,
            String eventType, String confirmationStatus, long revenueMinor, String currency,
            Instant occurredAt
    ) {}

    public record CurrencyAnalyticsRow(
            String currency,
            long impressions,
            long clicks,
            long spendMinor,
            Double ctrPercent,
            Long cpcMinor,
            long attributedLeads,
            long confirmedLeads,
            long estimatedLeads,
            Long costPerLeadMinor,
            long attributedBookings,
            Long costPerBookingMinor,
            long confirmedRevenueMinor,
            long estimatedRevenueMinor,
            Double roas,
            String metricBasis
    ) {}

    public record CampaignAnalyticsRow(
            UUID campaignId,
            String campaignName,
            String status,
            String currency,
            String sourceKind,
            long impressions,
            long clicks,
            long spendMinor,
            Double ctrPercent,
            Long cpcMinor,
            long attributedLeads,
            Long costPerLeadMinor,
            long attributedBookings,
            Long costPerBookingMinor,
            long confirmedRevenueMinor,
            long estimatedRevenueMinor,
            Double roas
    ) {}

    public record AdsAnalyticsResponse(
            boolean liveSpendingEnabled,
            String mode,
            List<CurrencyAnalyticsRow> totalsByCurrency,
            List<CampaignAnalyticsRow> campaigns
    ) {}

    public record SocialPostResponse(
            UUID id, String platform, String caption, String mediaUrl,
            String status, Instant scheduledAt, Instant createdAt
    ) {}
}
