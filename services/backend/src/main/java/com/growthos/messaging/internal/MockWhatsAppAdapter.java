package com.growthos.messaging.internal;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Zero-cost deterministic local WhatsApp adapter for development and automated testing (NFR-009).
 * Never sends real external messages.
 */
@Component
class MockWhatsAppAdapter implements WhatsAppAdapter {

    static final String CODE = "MOCK_WHATSAPP";

    @Override
    public String providerCode() {
        return CODE;
    }

    @Override
    public SendResult sendMessage(SendCommand command) {
        String text = command.textBody() == null ? "" : command.textBody();
        if (text.contains("[SIMULATE_RETRYABLE_ERROR]")) {
            return new SendResult(false, true, null, "MOCK_503", "Simulated transient provider failure.");
        }
        if (text.contains("[SIMULATE_PERMANENT_ERROR]")) {
            return new SendResult(false, false, null, "MOCK_400", "Simulated permanent provider rejection.");
        }
        if (text.contains("[SIMULATE_AMBIGUOUS_TIMEOUT]")) {
            throw new RuntimeException("Simulated network read timeout after provider accepted request.");
        }
        String mockId = "wamid.mock." + UUID.randomUUID().toString().replace("-", "");
        return new SendResult(true, false, mockId, null, null);
    }

    @Override
    public List<TemplateInfo> listTemplates(String apiVersion, String wabaId, String accessToken) {
        return List.of(
                new TemplateInfo("booking_reminder", "en", "UTILITY", "APPROVED"),
                new TemplateInfo("seasonal_offer", "en", "MARKETING", "APPROVED")
        );
    }
}
