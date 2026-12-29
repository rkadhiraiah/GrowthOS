package com.growthos.ads.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ad_accounts")
class AdAccountEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "connection_id", nullable = false)
    private UUID connectionId;

    @Column(name = "provider_account_id", nullable = false, length = 80)
    private String providerAccountId;

    @Column(name = "account_name", nullable = false, length = 160)
    private String accountName;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false, length = 64)
    private String timezone;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(name = "daily_spend_cap_minor", nullable = false)
    private long dailySpendCapMinor;

    @Column(name = "last_synced_at")
    private Instant lastSyncedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AdAccountEntity() {}

    AdAccountEntity(
            UUID id, UUID tenantId, UUID connectionId, String providerAccountId,
            String accountName, String currency, String timezone, long dailySpendCapMinor, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.connectionId = connectionId;
        this.providerAccountId = providerAccountId;
        this.accountName = accountName;
        this.currency = currency;
        this.timezone = timezone;
        this.status = "ACTIVE";
        this.dailySpendCapMinor = dailySpendCapMinor;
        this.createdAt = now;
        this.updatedAt = now;
    }

    void markSynced(String accountName, String status, Instant now) {
        if (accountName != null && !accountName.isBlank()) this.accountName = accountName;
        if (status != null && !status.isBlank()) this.status = status;
        this.lastSyncedAt = now;
        this.updatedAt = now;
    }

    UUID getId() { return id; }
    UUID getTenantId() { return tenantId; }
    UUID getConnectionId() { return connectionId; }
    String getProviderAccountId() { return providerAccountId; }
    String getAccountName() { return accountName; }
    String getCurrency() { return currency; }
    String getTimezone() { return timezone; }
    String getStatus() { return status; }
    long getDailySpendCapMinor() { return dailySpendCapMinor; }
    Instant getLastSyncedAt() { return lastSyncedAt; }
    Instant getCreatedAt() { return createdAt; }
}
