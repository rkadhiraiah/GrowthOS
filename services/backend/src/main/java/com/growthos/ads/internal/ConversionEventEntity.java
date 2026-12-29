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
@Table(name = "conversion_events")
class ConversionEventEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "campaign_id", nullable = false)
    private UUID campaignId;

    @Column(name = "lead_attribution_id")
    private UUID leadAttributionId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "booking_id")
    private UUID bookingId;

    @Column(name = "event_type", nullable = false, length = 32)
    private String eventType;

    @Column(name = "confirmation_status", nullable = false, length = 24)
    private String confirmationStatus;

    @Column(name = "revenue_minor", nullable = false)
    private long revenueMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "idempotency_key", nullable = false, length = 180)
    private String idempotencyKey;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    protected ConversionEventEntity() {}

    ConversionEventEntity(
            UUID id, UUID tenantId, UUID campaignId, UUID leadAttributionId, UUID customerId,
            UUID bookingId, String eventType, String confirmationStatus,
            long revenueMinor, String currency, String idempotencyKey, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.campaignId = campaignId;
        this.leadAttributionId = leadAttributionId;
        this.customerId = customerId;
        this.bookingId = bookingId;
        this.eventType = eventType;
        this.confirmationStatus = confirmationStatus;
        this.revenueMinor = revenueMinor;
        this.currency = currency;
        this.idempotencyKey = idempotencyKey;
        this.occurredAt = now;
    }

    UUID getId() { return id; }
    UUID getTenantId() { return tenantId; }
    UUID getCampaignId() { return campaignId; }
    UUID getLeadAttributionId() { return leadAttributionId; }
    UUID getCustomerId() { return customerId; }
    UUID getBookingId() { return bookingId; }
    String getEventType() { return eventType; }
    String getConfirmationStatus() { return confirmationStatus; }
    long getRevenueMinor() { return revenueMinor; }
    String getCurrency() { return currency; }
    Instant getOccurredAt() { return occurredAt; }
}
