package com.growthos.campaign.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "dead_letter_jobs")
public class DeadLetterJobEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "campaign_id", nullable = false)
    private UUID campaignId;

    @Column(name = "job_id", nullable = false)
    private UUID jobId;

    @Column(name = "recipient_id", nullable = false)
    private UUID recipientId;

    @Column(name = "reason_code", nullable = false, length = 64)
    private String reasonCode;

    @Column(name = "error_summary", length = 400)
    private String errorSummary;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(nullable = false)
    private boolean resolved;

    @Column(name = "resolved_by")
    private UUID resolvedBy;

    @Column(name = "resolution_note", length = 300)
    private String resolutionNote;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    protected DeadLetterJobEntity() {}

    public DeadLetterJobEntity(
            UUID id, UUID tenantId, UUID campaignId, UUID jobId, UUID recipientId,
            String reasonCode, String errorSummary, int attemptCount, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.campaignId = campaignId;
        this.jobId = jobId;
        this.recipientId = recipientId;
        this.reasonCode = reasonCode;
        this.errorSummary = errorSummary;
        this.attemptCount = attemptCount;
        this.resolved = false;
        this.createdAt = now;
    }

    public void resolve(UUID actorId, String note, Instant now) {
        this.resolved = true;
        this.resolvedBy = actorId;
        this.resolutionNote = note;
        this.resolvedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getCampaignId() { return campaignId; }
    public UUID getJobId() { return jobId; }
    public UUID getRecipientId() { return recipientId; }
    public String getReasonCode() { return reasonCode; }
    public String getErrorSummary() { return errorSummary; }
    public int getAttemptCount() { return attemptCount; }
    public boolean isResolved() { return resolved; }
    public String getResolutionNote() { return resolutionNote; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getResolvedAt() { return resolvedAt; }
}
