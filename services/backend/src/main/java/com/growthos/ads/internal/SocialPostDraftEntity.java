package com.growthos.ads.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "social_post_drafts")
class SocialPostDraftEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false, length = 24)
    private String platform;

    @Column(nullable = false, length = 2200)
    private String caption;

    @Column(name = "media_url", length = 500)
    private String mediaUrl;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(name = "scheduled_at")
    private Instant scheduledAt;

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SocialPostDraftEntity() {}

    SocialPostDraftEntity(UUID id, UUID tenantId, String platform, String caption, String mediaUrl, Instant scheduledAt, UUID createdBy, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.platform = platform;
        this.caption = caption;
        this.mediaUrl = mediaUrl;
        this.status = "DRAFT";
        this.scheduledAt = scheduledAt;
        this.createdBy = createdBy;
        this.createdAt = now;
        this.updatedAt = now;
    }

    UUID getId() { return id; }
    String getPlatform() { return platform; }
    String getCaption() { return caption; }
    String getMediaUrl() { return mediaUrl; }
    String getStatus() { return status; }
    Instant getScheduledAt() { return scheduledAt; }
    Instant getCreatedAt() { return createdAt; }
}
