package com.growthos.messaging.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "webhook_events")
class WebhookEventEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "channel_connection_id", nullable = false)
    private UUID channelConnectionId;

    @Column(name = "idempotency_key", nullable = false, length = 200)
    private String idempotencyKey;

    @Column(name = "event_type", nullable = false, length = 48)
    private String eventType;

    @Column(name = "signature_valid", nullable = false)
    private boolean signatureValid;

    @Column(name = "processing_status", nullable = false, length = 24)
    private String processingStatus;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "payload_sha256", nullable = false, length = 64)
    private String payloadSha256;

    @Column(name = "error_summary", length = 300)
    private String errorSummary;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    @Column(name = "retention_until", nullable = false)
    private Instant retentionUntil;

    protected WebhookEventEntity() {}

    WebhookEventEntity(
            UUID id, UUID tenantId, UUID channelConnectionId, String idempotencyKey,
            String eventType, boolean signatureValid, String processingStatus,
            String payloadSha256, String errorSummary, Instant now, Instant retentionUntil
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.channelConnectionId = channelConnectionId;
        this.idempotencyKey = idempotencyKey;
        this.eventType = eventType;
        this.signatureValid = signatureValid;
        this.processingStatus = processingStatus;
        this.payloadSha256 = payloadSha256;
        this.errorSummary = errorSummary;
        this.receivedAt = now;
        this.processedAt = now;
        this.retentionUntil = retentionUntil;
    }
}
