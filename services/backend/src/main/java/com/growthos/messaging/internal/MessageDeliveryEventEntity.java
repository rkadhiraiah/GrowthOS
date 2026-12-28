package com.growthos.messaging.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "message_delivery_events")
class MessageDeliveryEventEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "message_id", nullable = false)
    private UUID messageId;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(name = "provider_timestamp")
    private Instant providerTimestamp;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @Column(name = "error_detail", length = 300)
    private String errorDetail;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected MessageDeliveryEventEntity() {}

    MessageDeliveryEventEntity(UUID id, UUID tenantId, UUID messageId, String status, Instant providerTimestamp, String errorCode, String errorDetail, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.messageId = messageId;
        this.status = status;
        this.providerTimestamp = providerTimestamp;
        this.errorCode = errorCode;
        this.errorDetail = errorDetail;
        this.createdAt = now;
    }
}
