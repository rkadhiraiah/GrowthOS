package com.growthos.ads.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "lead_attributions")
class LeadAttributionEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "lead_id", nullable = false)
    private UUID leadId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "campaign_id", nullable = false)
    private UUID campaignId;

    @Column(name = "ad_set_id")
    private UUID adSetId;

    @Column(name = "provider_ad_id", length = 120)
    private String providerAdId;

    @Column(name = "lead_form_id", length = 120)
    private String leadFormId;

    @Column(name = "referral_source", nullable = false, length = 80)
    private String referralSource;

    @Column(name = "utm_source", length = 80)
    private String utmSource;

    @Column(name = "utm_medium", length = 80)
    private String utmMedium;

    @Column(name = "utm_campaign", length = 120)
    private String utmCampaign;

    @Column(name = "ctwa_clid", length = 160)
    private String ctwaClid;

    @Column(name = "attribution_confidence", nullable = false, length = 24)
    private String attributionConfidence;

    @Column(name = "idempotency_key", nullable = false, length = 180)
    private String idempotencyKey;

    @Column(name = "attributed_at", nullable = false)
    private Instant attributedAt;

    protected LeadAttributionEntity() {}

    LeadAttributionEntity(
            UUID id, UUID tenantId, UUID leadId, UUID customerId, UUID campaignId, UUID adSetId,
            String providerAdId, String leadFormId, String referralSource,
            String utmSource, String utmMedium, String utmCampaign, String ctwaClid,
            String attributionConfidence, String idempotencyKey, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.leadId = leadId;
        this.customerId = customerId;
        this.campaignId = campaignId;
        this.adSetId = adSetId;
        this.providerAdId = providerAdId;
        this.leadFormId = leadFormId;
        this.referralSource = referralSource;
        this.utmSource = utmSource;
        this.utmMedium = utmMedium;
        this.utmCampaign = utmCampaign;
        this.ctwaClid = ctwaClid;
        this.attributionConfidence = attributionConfidence;
        this.idempotencyKey = idempotencyKey;
        this.attributedAt = now;
    }

    UUID getId() { return id; }
    UUID getTenantId() { return tenantId; }
    UUID getLeadId() { return leadId; }
    UUID getCustomerId() { return customerId; }
    UUID getCampaignId() { return campaignId; }
    String getProviderAdId() { return providerAdId; }
    String getLeadFormId() { return leadFormId; }
    String getReferralSource() { return referralSource; }
    String getUtmSource() { return utmSource; }
    String getUtmMedium() { return utmMedium; }
    String getUtmCampaign() { return utmCampaign; }
    String getCtwaClid() { return ctwaClid; }
    String getAttributionConfidence() { return attributionConfidence; }
    Instant getAttributedAt() { return attributedAt; }
}
