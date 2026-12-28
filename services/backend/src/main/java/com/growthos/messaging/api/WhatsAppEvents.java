package com.growthos.messaging.api;

import java.time.Instant;
import java.util.UUID;

/**
 * Domain events published by the Messaging Engine for future Agentic AI and Analytics modules.
 * Core messaging works with zero AI inference enabled (NFR-007).
 */
public final class WhatsAppEvents {

    private WhatsAppEvents() {
    }

    public record MessageReceived(UUID tenantId, UUID conversationId, UUID messageId, UUID customerId, String providerMessageId, Instant occurredAt) {}
    public record ConversationStarted(UUID tenantId, UUID conversationId, UUID customerId, Instant occurredAt) {}
    public record CustomerIdentified(UUID tenantId, UUID customerId, boolean newlyCreated, Instant occurredAt) {}
    public record LeadCaptured(UUID tenantId, UUID leadId, UUID customerId, UUID conversationId, String source, Instant occurredAt) {}
    public record MessageSent(UUID tenantId, UUID conversationId, UUID messageId, String providerMessageId, String category, Instant occurredAt) {}
    public record MessageDelivered(UUID tenantId, UUID messageId, String status, Instant occurredAt) {}
    public record MessageFailed(UUID tenantId, UUID messageId, String errorCode, String errorDetail, Instant occurredAt) {}
    public record ConsentWithdrawn(UUID tenantId, UUID customerId, String channel, String category, String source, Instant occurredAt) {}
}
