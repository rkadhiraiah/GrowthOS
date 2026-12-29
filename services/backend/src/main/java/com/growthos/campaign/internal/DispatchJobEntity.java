package com.growthos.campaign.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "dispatch_jobs")
public class DispatchJobEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "campaign_id", nullable = false)
    private UUID campaignId;

    @Column(name = "recipient_id", nullable = false)
    private UUID recipientId;

    @Column(name = "idempotency_key", nullable = false, length = 180)
    private String idempotencyKey;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts;

    @Column(name = "next_run_at", nullable = false)
    private Instant nextRunAt;

    @Column(name = "locked_by", length = 120)
    private String lockedBy;

    @Column(name = "locked_at")
    private Instant lockedAt;

    @Column(name = "last_error_code", length = 64)
    private String lastErrorCode;

    @Column(name = "last_error", length = 400)
    private String lastError;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected DispatchJobEntity() {}

    public DispatchJobEntity(
            UUID id, UUID tenantId, UUID campaignId, UUID recipientId,
            String idempotencyKey, int maxAttempts, Instant nextRunAt, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.campaignId = campaignId;
        this.recipientId = recipientId;
        this.idempotencyKey = idempotencyKey;
        this.status = "PENDING";
        this.attemptCount = 0;
        this.maxAttempts = maxAttempts;
        this.nextRunAt = nextRunAt;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void markAttemptStarted(String workerId, Instant now) {
        this.status = "PROCESSING";
        this.attemptCount++;
        this.lockedBy = workerId;
        this.lockedAt = now;
        this.updatedAt = now;
    }

    public void markOutcome(String status, Instant nextRunAt, String errCode, String errMsg, Instant now) {
        this.status = status;
        if (nextRunAt != null) this.nextRunAt = nextRunAt;
        this.lastErrorCode = errCode;
        this.lastError = errMsg == null ? null : errMsg.substring(0, Math.min(390, errMsg.length()));
        this.lockedBy = null;
        this.lockedAt = null;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getCampaignId() { return campaignId; }
    public UUID getRecipientId() { return recipientId; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getStatus() { return status; }
    public int getAttemptCount() { return attemptCount; }
    public int getMaxAttempts() { return maxAttempts; }
    public Instant getNextRunAt() { return nextRunAt; }
    public String getLastErrorCode() { return lastErrorCode; }
    public String getLastError() { return lastError; }
    public Instant getCreatedAt() { return createdAt; }
}
