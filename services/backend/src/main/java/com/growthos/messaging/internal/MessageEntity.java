package com.growthos.messaging.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "messages")
class MessageEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "conversation_id", nullable = false)
    private UUID conversationId;

    @Column(nullable = false, length = 16)
    private String direction;

    @Column(name = "provider_message_id", length = 160)
    private String providerMessageId;

    @Column(name = "message_type", nullable = false, length = 24)
    private String messageType;

    @Column(nullable = false, length = 24)
    private String category;

    @Column(name = "template_name", length = 160)
    private String templateName;

    @Column(name = "body_text", columnDefinition = "text")
    private String bodyText;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @Column(name = "error_message", length = 300)
    private String errorMessage;

    @Column(name = "idempotency_key", length = 160)
    private String idempotencyKey;

    @Column(name = "sent_by_user_id")
    private UUID sentByUserId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MessageEntity() {}

    MessageEntity(
            UUID id, UUID tenantId, UUID conversationId, String direction, String providerMessageId,
            String messageType, String category, String templateName, String bodyText,
            String status, String idempotencyKey, UUID sentByUserId, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.conversationId = conversationId;
        this.direction = direction;
        this.providerMessageId = providerMessageId;
        this.messageType = messageType;
        this.category = category;
        this.templateName = templateName;
        this.bodyText = bodyText;
        this.status = status;
        this.idempotencyKey = idempotencyKey;
        this.sentByUserId = sentByUserId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    UUID getId() { return id; }
    UUID getTenantId() { return tenantId; }
    UUID getConversationId() { return conversationId; }
    String getDirection() { return direction; }
    String getProviderMessageId() { return providerMessageId; }
    String getMessageType() { return messageType; }
    String getCategory() { return category; }
    String getTemplateName() { return templateName; }
    String getBodyText() { return bodyText; }
    String getStatus() { return status; }
    String getErrorCode() { return errorCode; }
    String getErrorMessage() { return errorMessage; }
    UUID getSentByUserId() { return sentByUserId; }
    Instant getCreatedAt() { return createdAt; }

    void markSent(String providerMessageId, Instant now) {
        this.providerMessageId = providerMessageId;
        this.status = "SENT";
        this.errorCode = null;
        this.errorMessage = null;
        this.updatedAt = now;
    }

    void markFailed(String errorCode, String errorMessage, Instant now) {
        this.status = "FAILED";
        this.errorCode = errorCode;
        this.errorMessage = errorMessage != null && errorMessage.length() > 300 ? errorMessage.substring(0, 300) : errorMessage;
        this.updatedAt = now;
    }

    boolean applyDeliveryStatus(String nextStatus, String errCode, String errDetail, Instant now) {
        int currentRank = rank(this.status);
        int nextRank = rank(nextStatus);
        if ("FAILED".equals(nextStatus)) {
            if ("READ".equals(this.status) || "DELIVERED".equals(this.status)) {
                return false;
            }
            markFailed(errCode, errDetail, now);
            return true;
        }
        if (nextRank <= currentRank) {
            return false;
        }
        this.status = nextStatus;
        this.updatedAt = now;
        return true;
    }

    private int rank(String s) {
        return switch (s) {
            case "QUEUED" -> 1;
            case "SENT" -> 2;
            case "DELIVERED" -> 3;
            case "READ" -> 4;
            default -> 0;
        };
    }
}
