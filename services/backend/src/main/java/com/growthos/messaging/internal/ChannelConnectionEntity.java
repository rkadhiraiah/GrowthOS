package com.growthos.messaging.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "channel_connections")
class ChannelConnectionEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "channel_key", nullable = false, unique = true, length = 80)
    private String channelKey;

    @Column(nullable = false, length = 32)
    private String provider;

    @Column(name = "display_name", nullable = false, length = 160)
    private String displayName;

    @Column(name = "waba_id", length = 80)
    private String wabaId;

    @Column(name = "phone_number_id", nullable = false, length = 80)
    private String phoneNumberId;

    @Column(name = "display_phone", length = 32)
    private String displayPhone;

    @Column(name = "api_version", nullable = false, length = 16)
    private String apiVersion;

    @Column(name = "encrypted_access_token", columnDefinition = "text")
    private String encryptedAccessToken;

    @Column(name = "encrypted_app_secret", columnDefinition = "text")
    private String encryptedAppSecret;

    @Column(name = "verify_token_hash", nullable = false, length = 128)
    private String verifyTokenHash;

    @Column(name = "key_version", nullable = false)
    private int keyVersion;

    @Column(name = "auto_create_lead", nullable = false)
    private boolean autoCreateLead;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ChannelConnectionEntity() {}

    ChannelConnectionEntity(
            UUID id, UUID tenantId, String channelKey, String provider, String displayName,
            String wabaId, String phoneNumberId, String displayPhone, String apiVersion,
            String encryptedAccessToken, String encryptedAppSecret, String verifyTokenHash,
            boolean autoCreateLead, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.channelKey = channelKey;
        this.provider = provider;
        this.displayName = displayName;
        this.wabaId = wabaId;
        this.phoneNumberId = phoneNumberId;
        this.displayPhone = displayPhone;
        this.apiVersion = apiVersion;
        this.encryptedAccessToken = encryptedAccessToken;
        this.encryptedAppSecret = encryptedAppSecret;
        this.verifyTokenHash = verifyTokenHash;
        this.keyVersion = 1;
        this.autoCreateLead = autoCreateLead;
        this.status = "ACTIVE";
        this.createdAt = now;
        this.updatedAt = now;
    }

    UUID getId() { return id; }
    UUID getTenantId() { return tenantId; }
    String getChannelKey() { return channelKey; }
    String getProvider() { return provider; }
    String getDisplayName() { return displayName; }
    String getWabaId() { return wabaId; }
    String getPhoneNumberId() { return phoneNumberId; }
    String getDisplayPhone() { return displayPhone; }
    String getApiVersion() { return apiVersion; }
    String getEncryptedAccessToken() { return encryptedAccessToken; }
    String getEncryptedAppSecret() { return encryptedAppSecret; }
    String getVerifyTokenHash() { return verifyTokenHash; }
    boolean isAutoCreateLead() { return autoCreateLead; }
    String getStatus() { return status; }
    Instant getCreatedAt() { return createdAt; }
    Instant getUpdatedAt() { return updatedAt; }

    void updateSettings(String displayName, String status, Boolean autoCreateLead, String encryptedAccessToken, String encryptedAppSecret, Instant now) {
        if (displayName != null && !displayName.isBlank()) this.displayName = displayName.trim();
        if (status != null && !status.isBlank()) this.status = status.trim().toUpperCase();
        if (autoCreateLead != null) this.autoCreateLead = autoCreateLead;
        if (encryptedAccessToken != null) this.encryptedAccessToken = encryptedAccessToken;
        if (encryptedAppSecret != null) this.encryptedAppSecret = encryptedAppSecret;
        this.updatedAt = now;
    }
}
