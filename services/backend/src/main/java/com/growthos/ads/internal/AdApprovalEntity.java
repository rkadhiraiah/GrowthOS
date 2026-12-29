package com.growthos.ads.internal;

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
@Table(name = "ad_approvals")
class AdApprovalEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "campaign_id", nullable = false)
    private UUID campaignId;

    @Column(name = "action_type", nullable = false, length = 32)
    private String actionType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "snapshot_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> snapshotJson;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "snapshot_sha256", nullable = false, length = 64)
    private String snapshotSha256;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(name = "requested_by", nullable = false)
    private UUID requestedBy;

    @Column(name = "decided_by")
    private UUID decidedBy;

    @Column(name = "decision_note", length = 300)
    private String decisionNote;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AdApprovalEntity() {}

    AdApprovalEntity(
            UUID id, UUID tenantId, UUID campaignId, String actionType, Map<String, Object> snapshotJson,
            String snapshotSha256, UUID requestedBy, Instant expiresAt, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.campaignId = campaignId;
        this.actionType = actionType;
        this.snapshotJson = snapshotJson;
        this.snapshotSha256 = snapshotSha256;
        this.status = "PENDING";
        this.requestedBy = requestedBy;
        this.expiresAt = expiresAt;
        this.createdAt = now;
    }

    void approve(UUID actorId, String note, Instant now) { this.status = "APPROVED"; this.decidedBy = actorId; this.decisionNote = note; this.decidedAt = now; }
    void reject(UUID actorId, String note, Instant now) { this.status = "REJECTED"; this.decidedBy = actorId; this.decisionNote = note; this.decidedAt = now; }
    void invalidate(Instant now) { this.status = "INVALIDATED"; this.decidedAt = now; }
    void expire() { this.status = "EXPIRED"; }

    UUID getId() { return id; }
    UUID getTenantId() { return tenantId; }
    UUID getCampaignId() { return campaignId; }
    String getActionType() { return actionType; }
    Map<String, Object> getSnapshotJson() { return snapshotJson; }
    String getSnapshotSha256() { return snapshotSha256; }
    String getStatus() { return status; }
    UUID getRequestedBy() { return requestedBy; }
    UUID getDecidedBy() { return decidedBy; }
    String getDecisionNote() { return decisionNote; }
    Instant getExpiresAt() { return expiresAt; }
    Instant getDecidedAt() { return decidedAt; }
    Instant getCreatedAt() { return createdAt; }
}
