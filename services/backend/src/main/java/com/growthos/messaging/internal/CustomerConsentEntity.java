package com.growthos.messaging.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "customer_consents")
class CustomerConsentEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(nullable = false, length = 24)
    private String channel;

    @Column(nullable = false, length = 24)
    private String category;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(nullable = false)
    private boolean suppressed;

    @Column(nullable = false, length = 80)
    private String source;

    @Column(name = "evidence_note", length = 300)
    private String evidenceNote;

    @Column(name = "recorded_by_user_id")
    private UUID recordedByUserId;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    @Column(name = "retention_until")
    private Instant retentionUntil;

    protected CustomerConsentEntity() {}

    CustomerConsentEntity(
            UUID id, UUID tenantId, UUID customerId, String channel, String category,
            String status, boolean suppressed, String source, String evidenceNote,
            UUID recordedByUserId, Instant recordedAt
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.customerId = customerId;
        this.channel = channel;
        this.category = category;
        this.status = status;
        this.suppressed = suppressed;
        this.source = source;
        this.evidenceNote = evidenceNote;
        this.recordedByUserId = recordedByUserId;
        this.recordedAt = recordedAt;
    }

    UUID getId() { return id; }
    UUID getCustomerId() { return customerId; }
    String getChannel() { return channel; }
    String getCategory() { return category; }
    String getStatus() { return status; }
    boolean isSuppressed() { return suppressed; }
    String getSource() { return source; }
    String getEvidenceNote() { return evidenceNote; }
    UUID getRecordedByUserId() { return recordedByUserId; }
    Instant getRecordedAt() { return recordedAt; }
}
