package com.growthos.ads.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "ad_insights")
class AdInsightEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "campaign_id", nullable = false)
    private UUID campaignId;

    @Column(name = "metric_date", nullable = false)
    private LocalDate metricDate;

    @Column(nullable = false)
    private long impressions;

    @Column(nullable = false)
    private long clicks;

    @Column(name = "spend_minor", nullable = false)
    private long spendMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "provider_leads", nullable = false)
    private long providerLeads;

    @Column(name = "source_kind", nullable = false, length = 24)
    private String sourceKind;

    @Column(name = "synced_at", nullable = false)
    private Instant syncedAt;

    protected AdInsightEntity() {}

    AdInsightEntity(
            UUID id, UUID tenantId, UUID campaignId, LocalDate metricDate, long impressions,
            long clicks, long spendMinor, String currency, long providerLeads, String sourceKind, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.campaignId = campaignId;
        this.metricDate = metricDate;
        this.impressions = impressions;
        this.clicks = clicks;
        this.spendMinor = spendMinor;
        this.currency = currency;
        this.providerLeads = providerLeads;
        this.sourceKind = sourceKind;
        this.syncedAt = now;
    }

    void update(long impressions, long clicks, long spendMinor, long providerLeads, Instant now) {
        this.impressions = impressions;
        this.clicks = clicks;
        this.spendMinor = spendMinor;
        this.providerLeads = providerLeads;
        this.syncedAt = now;
    }

    UUID getId() { return id; }
    UUID getTenantId() { return tenantId; }
    UUID getCampaignId() { return campaignId; }
    LocalDate getMetricDate() { return metricDate; }
    long getImpressions() { return impressions; }
    long getClicks() { return clicks; }
    long getSpendMinor() { return spendMinor; }
    String getCurrency() { return currency; }
    long getProviderLeads() { return providerLeads; }
    String getSourceKind() { return sourceKind; }
    Instant getSyncedAt() { return syncedAt; }
}
