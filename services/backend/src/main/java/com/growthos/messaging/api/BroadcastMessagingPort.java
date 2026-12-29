package com.growthos.messaging.api;

import java.util.Optional;
import java.util.UUID;

/**
 * Controlled broadcast & consent port exposed to Campaign/Automation modules via NamedInterface("api").
 * Live Meta sending remains disabled by default; local dev runs MockWhatsAppAdapter exclusively.
 */
public interface BroadcastMessagingPort {

    Optional<ChannelInfo> findChannel(UUID tenantId, UUID channelConnectionId);

    Optional<TemplateInfo> findTemplate(UUID tenantId, UUID templateId);

    boolean hasActiveMarketingConsent(UUID tenantId, UUID customerId, String channel);

    DispatchResult dispatchTemplateMessage(DispatchCommand command);

    Optional<String> getMessageStatus(UUID tenantId, UUID messageId);

    record ChannelInfo(UUID id, String provider, String status, boolean mockMode, String apiVersion, String phoneNumberId) {}

    record TemplateInfo(
            UUID id, UUID channelConnectionId, String templateName, String language,
            String category, String bodyTemplate, String approvalStatus,
            long estimatedUnitCostMinor, String currency
    ) {}

    record DispatchCommand(
            UUID tenantId,
            UUID channelConnectionId,
            UUID customerId,
            String customerPhone,
            UUID templateId,
            String templateName,
            String templateLanguage,
            String renderedBody,
            String idempotencyKey,
            long estimatedCostMinor,
            String currency
    ) {}

    enum DispatchOutcome {
        SENT,
        SKIPPED_NO_CONSENT,
        RETRYABLE_FAILURE,
        NON_RETRYABLE_FAILURE,
        AMBIGUOUS_OUTCOME
    }

    record DispatchResult(
            DispatchOutcome outcome,
            UUID messageId,
            String providerMessageId,
            String errorCode,
            String errorMessage
    ) {}
}
