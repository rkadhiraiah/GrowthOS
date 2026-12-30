package com.growthos.campaign.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "broadcast_recipients")
public class BroadcastRecipientEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "campaign_id", nullable = false)
    private UUID campaignId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "phone_normalized", length = 32)
    private String phoneNormalized;

    @Column(name = "customer_name", length = 160)
    private String customerName;

    @Column(nullable = false, length = 36)
    private String status;

    @Column(name = "skip_reason", length = 200)
    private String skipReason;

    @Column(name = "idempotency_key", nullable = false, length = 180)
    private String idempotencyKey;

    @Column(name = "message_id")
    private UUID messageId;

    @Column(name = "provider_message_id", length = 160)
    private String providerMessageId;

    @Column(name = "estimated_cost_minor", nullable = false)
    private long estimatedCostMinor;

    @Column(name = "dispatched_at")
    private Instant dispatchedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected BroadcastRecipientEntity() {}

    public BroadcastRecipientEntity(
            UUID id, UUID tenantId, UUID campaignId, UUID customerId,
            String phoneNormalized, String customerName, String status,
            String skipReason, String idempotencyKey, long estimatedCostMinor, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.campaignId = campaignId;
        this.customerId = customerId;
        this.phoneNormalized = phoneNormalized;
        this.customerName = customerName;
        this.status = status;
        this.skipReason = skipReason;
        this.idempotencyKey = idempotencyKey;
        this.estimatedCostMinor = estimatedCostMinor;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void markSent(UUID messageId, String providerMessageId, Instant now) {
        this.status = "SENT";
        this.messageId = messageId;
        this.providerMessageId = providerMessageId;
        this.dispatchedAt = now;
        this.updatedAt = now;
    }

    public void markPendingReconciliation(UUID messageId, String reason, Instant now) {
        this.status = "PENDING_RECONCILIATION";
        if (messageId != null) this.messageId = messageId;
        if (reason != null) this.skipReason = reason;
        this.updatedAt = now;
    }

    public void markStatus(String status, String reason, Instant now) {
        this.status = status;
        if (reason != null) this.skipReason = reason;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getCampaignId() { return campaignId; }
    public UUID getCustomerId() { return customerId; }
    public String getPhoneNormalized() { return phoneNormalized; }
    public String getCustomerName() { return customerName; }
    public String getStatus() { return status; }
    public String getSkipReason() { return skipReason; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public UUID getMessageId() { return messageId; }
    public String getProviderMessageId() { return providerMessageId; }
    public long getEstimatedCostMinor() { return estimatedCostMinor; }
    public Instant getDispatchedAt() { return dispatchedAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
