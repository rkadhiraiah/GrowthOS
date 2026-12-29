package com.growthos.ads.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ad_sync_jobs")
class AdSyncJobEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "connection_id", nullable = false)
    private UUID connectionId;

    @Column(name = "idempotency_key", nullable = false, length = 160)
    private String idempotencyKey;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(name = "accounts_synced", nullable = false)
    private int accountsSynced;

    @Column(name = "campaigns_synced", nullable = false)
    private int campaignsSynced;

    @Column(name = "insights_synced", nullable = false)
    private int insightsSynced;

    @Column(name = "error_message", length = 400)
    private String errorMessage;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected AdSyncJobEntity() {}

    AdSyncJobEntity(UUID id, UUID tenantId, UUID connectionId, String idempotencyKey, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.connectionId = connectionId;
        this.idempotencyKey = idempotencyKey;
        this.status = "RUNNING";
        this.startedAt = now;
    }

    void finish(String status, int accounts, int campaigns, int insights, String err, Instant now) {
        this.status = status;
        this.accountsSynced = accounts;
        this.campaignsSynced = campaigns;
        this.insightsSynced = insights;
        this.errorMessage = err == null ? null : err.substring(0, Math.min(390, err.length()));
        this.completedAt = now;
    }

    UUID getId() { return id; }
    UUID getTenantId() { return tenantId; }
    UUID getConnectionId() { return connectionId; }
    String getIdempotencyKey() { return idempotencyKey; }
    String getStatus() { return status; }
    int getAccountsSynced() { return accountsSynced; }
    int getCampaignsSynced() { return campaignsSynced; }
    int getInsightsSynced() { return insightsSynced; }
    String getErrorMessage() { return errorMessage; }
    Instant getStartedAt() { return startedAt; }
    Instant getCompletedAt() { return completedAt; }
}
