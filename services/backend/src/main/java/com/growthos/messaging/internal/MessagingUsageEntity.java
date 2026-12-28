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
@Table(name = "messaging_usage")
class MessagingUsageEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "message_id", nullable = false)
    private UUID messageId;

    @Column(name = "channel_connection_id", nullable = false)
    private UUID channelConnectionId;

    @Column(nullable = false, length = 24)
    private String category;

    @Column(nullable = false, length = 16)
    private String direction;

    @Column(name = "unit_cost_minor", nullable = false)
    private long unitCostMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "is_estimated", nullable = false)
    private boolean estimated;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    protected MessagingUsageEntity() {}

    MessagingUsageEntity(
            UUID id, UUID tenantId, UUID messageId, UUID channelConnectionId,
            String category, String direction, long unitCostMinor, String currency, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.messageId = messageId;
        this.channelConnectionId = channelConnectionId;
        this.category = category;
        this.direction = direction;
        this.unitCostMinor = unitCostMinor;
        this.currency = currency;
        this.estimated = true;
        this.recordedAt = now;
    }
}
