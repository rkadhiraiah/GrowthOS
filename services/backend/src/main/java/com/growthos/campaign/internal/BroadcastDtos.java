package com.growthos.campaign.internal;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class BroadcastDtos {

    private BroadcastDtos() {}

    public record SegmentResponse(
            UUID id, String name, String description, Map<String, Object> filtersJson,
            Instant createdAt
    ) {}

    public record RecipientPreviewRow(
            UUID customerId, String customerName, String phone, boolean eligible, String exclusionReason
    ) {}

    public record AudiencePreviewResponse(
            int totalMatched, int eligibleCount, int excludedNoConsent,
            int excludedNoPhone, int excludedArchived,
            long estimatedCostMinor, String currency, List<RecipientPreviewRow> sample
    ) {}

    public record CampaignResponse(
            UUID id, String name, String description, UUID segmentId,
            UUID channelConnectionId, UUID templateId, Map<String, Object> templateParamsJson,
            String status, int maxRecipients, int rateLimitPerMinute,
            long spendingLimitMinor, int estimatedRecipientCount, long estimatedCostMinor,
            String currency, Instant scheduledAt, String approvalSnapshotSha256,
            Instant approvedAt, Instant startedAt, Instant completedAt, Instant createdAt
    ) {}

    public record ApprovalResponse(
            UUID id, UUID campaignId, Map<String, Object> snapshotJson, String snapshotSha256,
            String status, UUID requestedBy, UUID decidedBy, String decisionNote,
            Instant expiresAt, Instant decidedAt, Instant createdAt
    ) {}

    public record RecipientResponse(
            UUID id, UUID customerId, String customerName, String phoneNormalized,
            String status, String skipReason, String idempotencyKey,
            UUID messageId, String providerMessageId, long estimatedCostMinor, Instant dispatchedAt
    ) {}

    public record DeadLetterResponse(
            UUID id, UUID campaignId, UUID jobId, UUID recipientId, String reasonCode,
            String errorSummary, int attemptCount, boolean resolved,
            String resolutionNote, Instant createdAt, Instant resolvedAt
    ) {}

    public record AnalyticsResponse(
            UUID campaignId, String status, long totalRecipients, long queued,
            long sent, long delivered, long read, long failed,
            long skippedConsent, long skippedNoPhone, long skippedLimit,
            long pendingReconciliation, long deadLetterCount,
            long estimatedCostMinor, long committedCostMinor, String currency
    ) {}

    public record DispatchRunResponse(int claimed, int sent, int skippedConsent, int retried, int deadLettered, int pendingReconciliation) {}
}
