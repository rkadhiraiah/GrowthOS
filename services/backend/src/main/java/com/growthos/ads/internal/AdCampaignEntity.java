package com.growthos.ads.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "ad_campaigns")
class AdCampaignEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "ad_account_id", nullable = false)
    private UUID adAccountId;

    @Column(name = "provider_campaign_id", length = 120)
    private String providerCampaignId;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(nullable = false, length = 48)
    private String objective;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(name = "budget_type", nullable = false, length = 16)
    private String budgetType;

    @Column(name = "budget_minor", nullable = false)
    private long budgetMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "audience_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> audienceJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "placements_json", nullable = false, columnDefinition = "jsonb")
    private List<String> placementsJson;

    @Column(name = "creative_headline", length = 200)
    private String creativeHeadline;

    @Column(name = "creative_body", length = 1000)
    private String creativeBody;

    @Column(name = "creative_cta", length = 48)
    private String creativeCta;

    @Column(name = "destination_url", length = 500)
    private String destinationUrl;

    @Column(name = "start_at")
    private Instant startAt;

    @Column(name = "end_at")
    private Instant endAt;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "approval_snapshot_sha256", length = 64)
    private String approvalSnapshotSha256;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "activated_at")
    private Instant activatedAt;

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AdCampaignEntity() {}

    AdCampaignEntity(
            UUID id, UUID tenantId, UUID adAccountId, String providerCampaignId,
            String name, String objective, String status, String budgetType, long budgetMinor,
            String currency, Map<String, Object> audienceJson, List<String> placementsJson,
            String creativeHeadline, String creativeBody, String creativeCta, String destinationUrl,
            Instant startAt, Instant endAt, UUID createdBy, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.adAccountId = adAccountId;
        this.providerCampaignId = providerCampaignId;
        this.name = name;
        this.objective = objective;
        this.status = status;
        this.budgetType = budgetType;
        this.budgetMinor = budgetMinor;
        this.currency = currency;
        this.audienceJson = audienceJson == null ? Map.of() : audienceJson;
        this.placementsJson = placementsJson == null ? List.of() : placementsJson;
        this.creativeHeadline = creativeHeadline;
        this.creativeBody = creativeBody;
        this.creativeCta = creativeCta;
        this.destinationUrl = destinationUrl;
        this.startAt = startAt;
        this.endAt = endAt;
        this.createdBy = createdBy;
        this.createdAt = now;
        this.updatedAt = now;
    }

    boolean applyMaterialUpdate(
            String name, String objective, Long budgetMinor, String budgetType,
            Map<String, Object> audienceJson, List<String> placementsJson,
            String creativeHeadline, String creativeBody, String creativeCta,
            String destinationUrl, Instant startAt, Instant endAt, Instant now
    ) {
        boolean invalidated = "APPROVED".equals(this.status) || "PENDING_APPROVAL".equals(this.status) || "ACTIVE".equals(this.status);
        if (name != null) this.name = name;
        if (objective != null) this.objective = objective;
        if (budgetMinor != null) this.budgetMinor = budgetMinor;
        if (budgetType != null) this.budgetType = budgetType;
        if (audienceJson != null) this.audienceJson = audienceJson;
        if (placementsJson != null) this.placementsJson = placementsJson;
        if (creativeHeadline != null) this.creativeHeadline = creativeHeadline;
        if (creativeBody != null) this.creativeBody = creativeBody;
        if (creativeCta != null) this.creativeCta = creativeCta;
        if (destinationUrl != null) this.destinationUrl = destinationUrl;
        if (startAt != null) this.startAt = startAt;
        if (endAt != null) this.endAt = endAt;
        if (invalidated) {
            this.status = "DRAFT";
            this.approvalSnapshotSha256 = null;
            this.approvedAt = null;
        }
        this.updatedAt = now;
        return invalidated;
    }

    void submitForApproval(Instant now) { this.status = "PENDING_APPROVAL"; this.updatedAt = now; }
    void markApproved(String hash, Instant now) { this.status = "APPROVED"; this.approvalSnapshotSha256 = hash; this.approvedAt = now; this.updatedAt = now; }
    void markRejected(Instant now) { this.status = "REJECTED"; this.approvalSnapshotSha256 = null; this.approvedAt = null; this.updatedAt = now; }
    void markActive(String providerCampaignId, Instant now) {
        if (providerCampaignId != null && !providerCampaignId.isBlank()) this.providerCampaignId = providerCampaignId;
        this.status = "ACTIVE";
        if (this.activatedAt == null) this.activatedAt = now;
        this.updatedAt = now;
    }
    void markPaused(Instant now) { this.status = "PAUSED"; this.updatedAt = now; }
    void markSynced(String name, String status, Instant now) {
        if (name != null && !name.isBlank()) this.name = name;
        if ("ACTIVE".equals(status) || "PAUSED".equals(status) || "COMPLETED".equals(status)) this.status = status;
        this.updatedAt = now;
    }

    UUID getId() { return id; }
    UUID getTenantId() { return tenantId; }
    UUID getAdAccountId() { return adAccountId; }
    String getProviderCampaignId() { return providerCampaignId; }
    String getName() { return name; }
    String getObjective() { return objective; }
    String getStatus() { return status; }
    String getBudgetType() { return budgetType; }
    long getBudgetMinor() { return budgetMinor; }
    String getCurrency() { return currency; }
    Map<String, Object> getAudienceJson() { return audienceJson; }
    List<String> getPlacementsJson() { return placementsJson; }
    String getCreativeHeadline() { return creativeHeadline; }
    String getCreativeBody() { return creativeBody; }
    String getCreativeCta() { return creativeCta; }
    String getDestinationUrl() { return destinationUrl; }
    Instant getStartAt() { return startAt; }
    Instant getEndAt() { return endAt; }
    String getApprovalSnapshotSha256() { return approvalSnapshotSha256; }
    Instant getApprovedAt() { return approvedAt; }
    Instant getActivatedAt() { return activatedAt; }
    Instant getCreatedAt() { return createdAt; }
}
