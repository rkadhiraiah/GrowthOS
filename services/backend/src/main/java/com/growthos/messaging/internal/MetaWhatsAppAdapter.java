package com.growthos.messaging.internal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Official Meta WhatsApp Business Platform (Cloud API) adapter.
 * Uses configurable Graph API base URL and version; zero hardcoded credentials.
 */
@Component
class MetaWhatsAppAdapter implements WhatsAppAdapter {

    static final String CODE = "META_CLOUD";

    private final String graphBaseUrl;
    private final String defaultApiVersion;
    private final RestClient restClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    MetaWhatsAppAdapter(
            @Value("${growthos.meta.graph-base-url:https://graph.facebook.com}") String graphBaseUrl,
            @Value("${growthos.meta.api-version:v22.0}") String defaultApiVersion
    ) {
        this.graphBaseUrl = graphBaseUrl.replaceAll("/+$", "");
        this.defaultApiVersion = defaultApiVersion;
        this.restClient = RestClient.create();
    }

    @Override
    public String providerCode() {
        return CODE;
    }

    @Override
    public SendResult sendMessage(SendCommand command) {
        if (command.accessToken() == null || command.accessToken().isBlank()) {
            return new SendResult(false, false, null, "MISSING_CREDENTIALS", "Channel access token is not configured.");
        }
        String version = (command.apiVersion() == null || command.apiVersion().isBlank()) ? defaultApiVersion : command.apiVersion();
        String uri = graphBaseUrl + "/" + version + "/" + command.phoneNumberId() + "/messages";

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("messaging_product", "whatsapp");
        payload.put("to", command.recipientPhone().replace("+", ""));

        if ("TEMPLATE".equals(command.messageType())) {
            payload.put("type", "template");
            payload.put("template", Map.of(
                    "name", command.templateName(),
                    "language", Map.of("code", command.templateLanguage() == null ? "en" : command.templateLanguage())
            ));
        } else {
            payload.put("type", "text");
            payload.put("text", Map.of("preview_url", false, "body", command.textBody() == null ? "" : command.textBody()));
        }

        try {
            String responseBody = restClient.post()
                    .uri(uri)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + command.accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(String.class);
            JsonNode json = objectMapper.readTree(responseBody == null ? "{}" : responseBody);
            String msgId = json.path("messages").path(0).path("id").asString("");
            if (msgId.isBlank()) {
                return new SendResult(false, true, null, "EMPTY_PROVIDER_ID", "Meta API did not return a message ID.");
            }
            return new SendResult(true, false, msgId, null, null);
        } catch (RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            boolean retryable = status == 429 || status >= 500;
            return new SendResult(false, retryable, null, "META_HTTP_" + status, "WhatsApp Cloud API returned HTTP " + status + ".");
        } catch (Exception ex) {
            return new SendResult(false, true, null, "NETWORK_ERROR", "Unable to reach WhatsApp Cloud API.");
        }
    }
}
