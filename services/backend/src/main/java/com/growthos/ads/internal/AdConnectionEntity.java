package com.growthos.ads.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ad_connections")
class AdConnectionEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "connection_key", nullable = false, length = 80)
    private String connectionKey;

    @Column(nullable = false, length = 32)
    private String provider;

    @Column(name = "display_name", nullable = false, length = 160)
    private String displayName;

    @Column(name = "business_id", length = 80)
    private String businessId;

    @Column(name = "api_version", nullable = false, length = 16)
    private String apiVersion;

    @Column(name = "encrypted_access_token", columnDefinition = "text")
    private String encryptedAccessToken;

    @Column(name = "encrypted_app_secret", columnDefinition = "text")
    private String encryptedAppSecret;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AdConnectionEntity() {}

    AdConnectionEntity(
            UUID id, UUID tenantId, String connectionKey, String provider, String displayName,
            String businessId, String apiVersion, String encryptedAccessToken,
            String encryptedAppSecret, UUID createdBy, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.connectionKey = connectionKey;
        this.provider = provider;
        this.displayName = displayName;
        this.businessId = businessId;
        this.apiVersion = apiVersion;
        this.encryptedAccessToken = encryptedAccessToken;
        this.encryptedAppSecret = encryptedAppSecret;
        this.status = "ACTIVE";
        this.createdBy = createdBy;
        this.createdAt = now;
        this.updatedAt = now;
    }

    UUID getId() { return id; }
    UUID getTenantId() { return tenantId; }
    String getConnectionKey() { return connectionKey; }
    String getProvider() { return provider; }
    String getDisplayName() { return displayName; }
    String getBusinessId() { return businessId; }
    String getApiVersion() { return apiVersion; }
    String getEncryptedAccessToken() { return encryptedAccessToken; }
    String getEncryptedAppSecret() { return encryptedAppSecret; }
    String getStatus() { return status; }
    Instant getCreatedAt() { return createdAt; }
}
