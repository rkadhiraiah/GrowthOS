package com.growthos.campaign.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "dispatch_attempts")
public class DispatchAttemptEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "job_id", nullable = false)
    private UUID jobId;

    @Column(name = "attempt_number", nullable = false)
    private int attemptNumber;

    @Column(nullable = false, length = 32)
    private String outcome;

    @Column(name = "provider_message_id", length = 160)
    private String providerMessageId;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @Column(name = "error_message", length = 400)
    private String errorMessage;

    @Column(nullable = false)
    private boolean retryable;

    @Column(name = "latency_ms", nullable = false)
    private long latencyMs;

    @Column(name = "attempted_at", nullable = false)
    private Instant attemptedAt;

    protected DispatchAttemptEntity() {}

    public DispatchAttemptEntity(
            UUID id, UUID tenantId, UUID jobId, int attemptNumber, String outcome,
            String providerMessageId, String errorCode, String errorMessage,
            boolean retryable, long latencyMs, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.jobId = jobId;
        this.attemptNumber = attemptNumber;
        this.outcome = outcome;
        this.providerMessageId = providerMessageId;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.retryable = retryable;
        this.latencyMs = latencyMs;
        this.attemptedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getJobId() { return jobId; }
    public int getAttemptNumber() { return attemptNumber; }
    public String getOutcome() { return outcome; }
    public String getErrorCode() { return errorCode; }
    public Instant getAttemptedAt() { return attemptedAt; }
}
