package com.growthos.messaging.internal;

import java.util.List;

/**
 * Provider abstraction for official WhatsApp Business messaging adapters.
 * Implementations must never use unofficial automation or browser scraping.
 */
public interface WhatsAppAdapter {

    String providerCode();

    SendResult sendMessage(SendCommand command);

    default StatusLookupResult fetchStatus(String apiVersion, String accessToken, String providerMessageId) {
        return new StatusLookupResult(false, null, "Status polling not supported by provider.");
    }

    default List<TemplateInfo> listTemplates(String apiVersion, String wabaId, String accessToken) {
        return List.of();
    }

    record SendCommand(
            String apiVersion,
            String phoneNumberId,
            String accessToken,
            String recipientPhone,
            String messageType,
            String textBody,
            String templateName,
            String templateLanguage,
            String idempotencyKey
    ) {
    }

    record SendResult(
            boolean success,
            boolean retryable,
            String providerMessageId,
            String errorCode,
            String errorMessage
    ) {
    }

    record StatusLookupResult(boolean supported, String status, String detail) {
    }

    record TemplateInfo(String name, String language, String category, String status) {
    }
}
