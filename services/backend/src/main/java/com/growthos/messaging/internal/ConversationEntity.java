package com.growthos.messaging.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "conversations")
class ConversationEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "channel_connection_id", nullable = false)
    private UUID channelConnectionId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "lead_id")
    private UUID leadId;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(name = "assigned_user_id")
    private UUID assignedUserId;

    @Column(name = "last_customer_message_at")
    private Instant lastCustomerMessageAt;

    @Column(name = "last_message_at", nullable = false)
    private Instant lastMessageAt;

    @Column(name = "last_message_preview", length = 200)
    private String lastMessagePreview;

    @Column(name = "unread_count", nullable = false)
    private int unreadCount;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ConversationEntity() {}

    ConversationEntity(UUID id, UUID tenantId, UUID channelConnectionId, UUID customerId, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.channelConnectionId = channelConnectionId;
        this.customerId = customerId;
        this.status = "OPEN";
        this.lastMessageAt = now;
        this.unreadCount = 0;
        this.createdAt = now;
        this.updatedAt = now;
    }

    UUID getId() { return id; }
    UUID getTenantId() { return tenantId; }
    UUID getChannelConnectionId() { return channelConnectionId; }
    UUID getCustomerId() { return customerId; }
    UUID getLeadId() { return leadId; }
    String getStatus() { return status; }
    UUID getAssignedUserId() { return assignedUserId; }
    Instant getLastCustomerMessageAt() { return lastCustomerMessageAt; }
    Instant getLastMessageAt() { return lastMessageAt; }
    String getLastMessagePreview() { return lastMessagePreview; }
    int getUnreadCount() { return unreadCount; }
    Instant getCreatedAt() { return createdAt; }

    void attachLead(UUID leadId, Instant now) {
        this.leadId = leadId;
        this.updatedAt = now;
    }

    void recordInbound(String preview, Instant now) {
        this.lastCustomerMessageAt = now;
        this.lastMessageAt = now;
        this.lastMessagePreview = truncate(preview);
        this.unreadCount += 1;
        if ("RESOLVED".equals(this.status)) {
            this.status = "OPEN";
        }
        this.updatedAt = now;
    }

    void recordOutbound(String preview, Instant now) {
        this.lastMessageAt = now;
        this.lastMessagePreview = truncate(preview);
        this.unreadCount = 0;
        this.updatedAt = now;
    }

    void updateStatus(String status, Instant now) {
        this.status = status;
        if ("RESOLVED".equals(status)) {
            this.unreadCount = 0;
        }
        this.updatedAt = now;
    }

    private String truncate(String s) {
        if (s == null) return null;
        return s.length() > 190 ? s.substring(0, 190) + "..." : s;
    }
}
