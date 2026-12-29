package com.growthos.campaign.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "broadcast_campaigns")
public class BroadcastCampaignEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(length = 400)
    private String description;

    @Column(name = "segment_id")
    private UUID segmentId;

    @Column(name = "channel_connection_id", nullable = false)
    private UUID channelConnectionId;

    @Column(name = "template_id", nullable = false)
    private UUID templateId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "template_params_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> templateParamsJson;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(name = "max_recipients", nullable = false)
    private int maxRecipients;

    @Column(name = "rate_limit_per_minute", nullable = false)
    private int rateLimitPerMinute;

    @Column(name = "spending_limit_minor", nullable = false)
    private long spendingLimitMinor;

    @Column(name = "estimated_recipient_count", nullable = false)
    private int estimatedRecipientCount;

    @Column(name = "estimated_cost_minor", nullable = false)
    private long estimatedCostMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "scheduled_at")
    private Instant scheduledAt;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "approval_snapshot_sha256", length = 64)
    private String approvalSnapshotSha256;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected BroadcastCampaignEntity() {}

    public BroadcastCampaignEntity(
            UUID id, UUID tenantId, String name, String description, UUID segmentId,
            UUID channelConnectionId, UUID templateId, Map<String, Object> templateParamsJson,
            int maxRecipients, int rateLimitPerMinute, long spendingLimitMinor,
            String currency, Instant scheduledAt, UUID createdBy, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.name = name;
        this.description = description;
        this.segmentId = segmentId;
        this.channelConnectionId = channelConnectionId;
        this.templateId = templateId;
        this.templateParamsJson = templateParamsJson == null ? Map.of() : templateParamsJson;
        this.status = "DRAFT";
        this.maxRecipients = maxRecipients;
        this.rateLimitPerMinute = rateLimitPerMinute;
        this.spendingLimitMinor = spendingLimitMinor;
        this.estimatedRecipientCount = 0;
        this.estimatedCostMinor = 0L;
        this.currency = currency;
        this.scheduledAt = scheduledAt;
        this.createdBy = createdBy;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public boolean updateDraftOrInvalidateApproval(
            String name, String description, UUID segmentId, UUID templateId,
            Map<String, Object> templateParamsJson, Integer maxRecipients,
            Integer rateLimitPerMinute, Long spendingLimitMinor, Instant scheduledAt, Instant now
    ) {
        boolean invalidated = "APPROVED".equals(this.status) || "PENDING_APPROVAL".equals(this.status);
        if (name != null) this.name = name;
        if (description != null) this.description = description;
        if (segmentId != null) this.segmentId = segmentId;
        if (templateId != null) this.templateId = templateId;
        if (templateParamsJson != null) this.templateParamsJson = templateParamsJson;
        if (maxRecipients != null) this.maxRecipients = maxRecipients;
        if (rateLimitPerMinute != null) this.rateLimitPerMinute = rateLimitPerMinute;
        if (spendingLimitMinor != null) this.spendingLimitMinor = spendingLimitMinor;
        if (scheduledAt != null) this.scheduledAt = scheduledAt;
        if (invalidated) {
            this.status = "DRAFT";
            this.approvalSnapshotSha256 = null;
            this.approvedAt = null;
        }
        this.updatedAt = now;
        return invalidated;
    }

    public void updateEstimates(int count, long costMinor, Instant now) {
        this.estimatedRecipientCount = count;
        this.estimatedCostMinor = costMinor;
        this.updatedAt = now;
    }

    public void submitForApproval(Instant now) { this.status = "PENDING_APPROVAL"; this.updatedAt = now; }
    public void markApproved(String snapshotHash, Instant now) { this.status = "APPROVED"; this.approvalSnapshotSha256 = snapshotHash; this.approvedAt = now; this.updatedAt = now; }
    public void markRejected(Instant now) { this.status = "REJECTED"; this.approvalSnapshotSha256 = null; this.approvedAt = null; this.updatedAt = now; }
    public void markScheduled(Instant when, Instant now) { this.status = "SCHEDULED"; this.scheduledAt = when; this.updatedAt = now; }
    public void markRunning(Instant now) { this.status = "RUNNING"; if (this.startedAt == null) this.startedAt = now; this.updatedAt = now; }
    public void markPaused(Instant now) { this.status = "PAUSED"; this.updatedAt = now; }
    public void markCancelled(Instant now) { this.status = "CANCELLED"; this.completedAt = now; this.updatedAt = now; }
    public void markCompleted(Instant now) { this.status = "COMPLETED"; this.completedAt = now; this.updatedAt = now; }
    public void markFailed(Instant now) { this.status = "FAILED"; this.completedAt = now; this.updatedAt = now; }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public UUID getSegmentId() { return segmentId; }
    public UUID getChannelConnectionId() { return channelConnectionId; }
    public UUID getTemplateId() { return templateId; }
    public Map<String, Object> getTemplateParamsJson() { return templateParamsJson; }
    public String getStatus() { return status; }
    public int getMaxRecipients() { return maxRecipients; }
    public int getRateLimitPerMinute() { return rateLimitPerMinute; }
    public long getSpendingLimitMinor() { return spendingLimitMinor; }
    public int getEstimatedRecipientCount() { return estimatedRecipientCount; }
    public long getEstimatedCostMinor() { return estimatedCostMinor; }
    public String getCurrency() { return currency; }
    public Instant getScheduledAt() { return scheduledAt; }
    public String getApprovalSnapshotSha256() { return approvalSnapshotSha256; }
    public Instant getApprovedAt() { return approvedAt; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public UUID getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
