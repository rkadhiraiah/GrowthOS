package com.growthos.messaging.internal;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class MessagingDtos {

    private MessagingDtos() {}

    public record ChannelResponse(
            UUID id,
            String channelKey,
            String provider,
            String displayName,
            String wabaId,
            String phoneNumberId,
            String displayPhone,
            String apiVersion,
            boolean hasAccessToken,
            boolean hasAppSecret,
            boolean autoCreateLead,
            String status,
            boolean mockMode,
            Instant createdAt
    ) {}

    public record ConversationResponse(
            UUID id,
            UUID channelConnectionId,
            String channelName,
            String provider,
            UUID customerId,
            String customerName,
            String customerPhone,
            String customerEmail,
            UUID leadId,
            String status,
            Instant lastCustomerMessageAt,
            Instant lastMessageAt,
            String lastMessagePreview,
            int unreadCount,
            boolean withinServiceWindow,
            boolean marketingConsentActive
    ) {}

    public record MessageResponse(
            UUID id,
            UUID conversationId,
            String direction,
            String providerMessageId,
            String messageType,
            String category,
            String templateName,
            String bodyText,
            String status,
            String errorCode,
            String errorMessage,
            UUID sentByUserId,
            Instant createdAt
    ) {}

    public record TemplateResponse(
            UUID id,
            UUID channelConnectionId,
            String templateName,
            String language,
            String category,
            String bodyTemplate,
            String approvalStatus,
            long estimatedUnitCostMinor,
            String currency
    ) {}

    public record ConsentResponse(
            UUID id,
            UUID customerId,
            String customerName,
            String channel,
            String category,
            String status,
            boolean suppressed,
            String source,
            String evidenceNote,
            UUID recordedByUserId,
            Instant recordedAt
    ) {}

    public record CurrencyCostTotal(String currency, long totalMinor, boolean estimated) {}

    public record MessagingSummaryResponse(
            long activeChannels,
            long openConversations,
            long handedOffConversations,
            long inboundMessages,
            long outboundMessages,
            long deliveredMessages,
            long failedMessages,
            long suppressedMarketingContacts,
            List<CurrencyCostTotal> estimatedCostByCurrency
    ) {}

    public record WebhookProcessResponse(String status, int processedMessages, int duplicateEvents, int statusUpdates) {}
}
