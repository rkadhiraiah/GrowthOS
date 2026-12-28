package com.growthos.integration;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.TimeZone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "growthos.dev-auth-enabled=false",
        "server.servlet.session.cookie.secure=false"
})
class Sprint5WhatsAppIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:pg17").asCompatibleSubstituteFor("postgres")
    );

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeAll
    static void setUtcTimezone() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    }

    @Test
    void fullWhatsAppWebhookInboundOutboundConsentOptOutAndIsolationFlow() throws Exception {
        registerUser("wa-ownera@clinic.in", "StrongPass!A1", "WA Owner A");
        registerUser("wa-ownerb@salon.in", "StrongPass!B1", "WA Owner B");

        MockHttpSession sessionA = login("wa-ownera@clinic.in", "StrongPass!A1");
        MockHttpSession sessionB = login("wa-ownerb@salon.in", "StrongPass!B1");

        String tenantA = createTenant(sessionA, "Dental WA A");
        String tenantB = createTenant(sessionB, "Salon WA B");

        String appSecret = "local-test-app-secret-0123456789";
        String verifyToken = "verify-token-clinic-a";

        // 1. Connect MOCK_WHATSAPP channel (verify secrets are NEVER returned!)
        MvcResult chRes = mockMvc.perform(post("/api/v1/tenants/" + tenantA + "/messaging/channels").with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channelKey\":\"clinic-a-wa\",\"provider\":\"MOCK_WHATSAPP\",\"displayName\":\"Clinic A WhatsApp\"," +
                                "\"phoneNumberId\":\"pn-clinic-a-1\",\"displayPhone\":\"+919900001111\"," +
                                "\"appSecret\":\"" + appSecret + "\",\"verifyToken\":\"" + verifyToken + "\",\"autoCreateLead\":true}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mockMode").value(true))
                .andExpect(jsonPath("$.hasAppSecret").value(true))
                .andExpect(jsonPath("$.appSecret").doesNotExist())
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andReturn();
        String channelAId = readJson(chRes).get("id").asString();

        // 2. Webhook GET challenge handshake
        mockMvc.perform(get("/api/v1/webhooks/whatsapp/clinic-a-wa")
                        .param("hub.mode", "subscribe")
                        .param("hub.verify_token", "wrong-token")
                        .param("hub.challenge", "abc123"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/webhooks/whatsapp/clinic-a-wa")
                        .param("hub.mode", "subscribe")
                        .param("hub.verify_token", verifyToken)
                        .param("hub.challenge", "challenge-ok-99"))
                .andExpect(status().isOk())
                .andExpect(content().string("challenge-ok-99"));

        // 3. Invalid HMAC signature rejected (401) and audited
        String inboundPayload = """
                {
                  "tenantId": "%s",
                  "entry": [{
                    "changes": [{
                      "value": {
                        "metadata": { "phone_number_id": "pn-clinic-a-1" },
                        "contacts": [{ "profile": { "name": "Priya Nair" } }],
                        "messages": [{ "id": "wamid.in.1001", "from": "919876543210", "type": "text", "text": { "body": "Hi, need dental checkup" } }]
                      }
                    }]
                  }]
                }
                """.formatted(tenantB); // Spoofed tenantId MUST be ignored!

        mockMvc.perform(post("/api/v1/webhooks/whatsapp/clinic-a-wa")
                        .header("X-Hub-Signature-256", "sha256=deadbeef")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(inboundPayload))
                .andExpect(status().isUnauthorized());

        Integer invalidSigAudits = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_logs WHERE tenant_id = ?::uuid AND action = 'WEBHOOK_SIGNATURE_INVALID'",
                Integer.class, tenantA
        );
        assertThat(invalidSigAudits).isEqualTo(1);

        // 4. Valid signed webhook accepted -> customer + conversation + inbound message + WhatsApp lead created in Tenant A (NOT Tenant B!)
        String validSig = hmacSha256(inboundPayload, appSecret);
        mockMvc.perform(post("/api/v1/webhooks/whatsapp/clinic-a-wa")
                        .header("X-Hub-Signature-256", validSig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(inboundPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processedMessages").value(1))
                .andExpect(jsonPath("$.duplicateEvents").value(0));

        // 5. Duplicate webhook safely ignored (idempotent!)
        mockMvc.perform(post("/api/v1/webhooks/whatsapp/clinic-a-wa")
                        .header("X-Hub-Signature-256", validSig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(inboundPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processedMessages").value(0))
                .andExpect(jsonPath("$.duplicateEvents").value(1));

        // Verify Tenant B got ZERO records despite spoofed payload tenantId
        mockMvc.perform(get("/api/v1/tenants/" + tenantB + "/messaging/conversations").session(sessionB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(0));

        // Verify Tenant A has 1 conversation linked to customer + WhatsApp lead
        JsonNode convPage = readJson(mockMvc.perform(get("/api/v1/tenants/" + tenantA + "/messaging/conversations").session(sessionA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].customerName").value("Priya Nair"))
                .andExpect(jsonPath("$.items[0].withinServiceWindow").value(true))
                .andExpect(jsonPath("$.items[0].leadId").isNotEmpty())
                .andReturn());
        String conversationId = convPage.get("items").get(0).get("id").asString();
        String customerId = convPage.get("items").get(0).get("customerId").asString();

        // Lead source must be 'WhatsApp'
        mockMvc.perform(get("/api/v1/tenants/" + tenantA + "/crm/leads?source=WhatsApp").session(sessionA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1));

        // 6. Existing customer matched by phone on 2nd message (no duplicate customer/conversation!)
        String secondPayload = """
                {
                  "entry": [{
                    "changes": [{
                      "value": {
                        "metadata": { "phone_number_id": "pn-clinic-a-1" },
                        "messages": [{ "id": "wamid.in.1002", "from": "+91 98765-43210", "type": "text", "text": { "body": "Saturday morning please" } }]
                      }
                    }]
                  }]
                }
                """;
        mockMvc.perform(post("/api/v1/webhooks/whatsapp/clinic-a-wa")
                        .header("X-Hub-Signature-256", hmacSha256(secondPayload, appSecret))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(secondPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processedMessages").value(1));

        mockMvc.perform(get("/api/v1/tenants/" + tenantA + "/crm/customers").session(sessionA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1));

        // 7. Outbound service reply with idempotency key prevents duplicate send
        MvcResult sent1 = mockMvc.perform(post("/api/v1/tenants/" + tenantA + "/messaging/conversations/" + conversationId + "/messages")
                        .with(csrf()).session(sessionA)
                        .header("Idempotency-Key", "reply-key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"messageType\":\"TEXT\",\"bodyText\":\"We have 10:30 AM available!\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SENT"))
                .andReturn();
        String outboundMsgId = readJson(sent1).get("id").asString();
        String providerMsgId = readJson(sent1).get("providerMessageId").asString();

        mockMvc.perform(post("/api/v1/tenants/" + tenantA + "/messaging/conversations/" + conversationId + "/messages")
                        .with(csrf()).session(sessionA)
                        .header("Idempotency-Key", "reply-key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"messageType\":\"TEXT\",\"bodyText\":\"We have 10:30 AM available!\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(outboundMsgId));

        // 8. Create APPROVED MARKETING template -> blocked without consent (409)
        mockMvc.perform(post("/api/v1/tenants/" + tenantA + "/messaging/templates").with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channelConnectionId\":\"" + channelAId + "\",\"templateName\":\"dental_promo\",\"language\":\"en\"," +
                                "\"category\":\"MARKETING\",\"bodyTemplate\":\"20% off checkup\",\"approvalStatus\":\"APPROVED\",\"estimatedUnitCostMinor\":86,\"currency\":\"INR\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/tenants/" + tenantA + "/messaging/conversations/" + conversationId + "/messages")
                        .with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"messageType\":\"TEMPLATE\",\"templateName\":\"dental_promo\",\"templateLanguage\":\"en\"}"))
                .andExpect(status().isConflict());

        // 9. Capture explicit MARKETING opt-in -> template now sends cleanly & records usage!
        mockMvc.perform(post("/api/v1/tenants/" + tenantA + "/messaging/consents").with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":\"" + customerId + "\",\"channel\":\"WHATSAPP\",\"category\":\"MARKETING\"," +
                                "\"status\":\"OPTED_IN\",\"source\":\"WEB_FORM\",\"evidenceNote\":\"Checked promo box\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.suppressed").value(false));

        mockMvc.perform(post("/api/v1/tenants/" + tenantA + "/messaging/conversations/" + conversationId + "/messages")
                        .with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"messageType\":\"TEMPLATE\",\"templateName\":\"dental_promo\",\"templateLanguage\":\"en\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SENT"));

        // 10. Inbound STOP keyword auto-suppresses marketing consent -> subsequent marketing send blocked (409)!
        String stopPayload = """
                {
                  "entry": [{
                    "changes": [{
                      "value": {
                        "metadata": { "phone_number_id": "pn-clinic-a-1" },
                        "messages": [{ "id": "wamid.in.stop1", "from": "919876543210", "type": "text", "text": { "body": "STOP" } }]
                      }
                    }]
                  }]
                }
                """;
        mockMvc.perform(post("/api/v1/webhooks/whatsapp/clinic-a-wa")
                        .header("X-Hub-Signature-256", hmacSha256(stopPayload, appSecret))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(stopPayload))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/tenants/" + tenantA + "/messaging/conversations/" + conversationId + "/messages")
                        .with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"messageType\":\"TEMPLATE\",\"templateName\":\"dental_promo\",\"templateLanguage\":\"en\"}"))
                .andExpect(status().isConflict());

        // 11. Delivery receipt webhook updates status monotonically (DELIVERED -> READ; stale SENT ignored)
        String receiptPayload = """
                {
                  "entry": [{
                    "changes": [{
                      "value": {
                        "metadata": { "phone_number_id": "pn-clinic-a-1" },
                        "statuses": [
                          { "id": "%s", "status": "delivered" },
                          { "id": "%s", "status": "read" },
                          { "id": "%s", "status": "sent" }
                        ]
                      }
                    }]
                  }]
                }
                """.formatted(providerMsgId, providerMsgId, providerMsgId);
        mockMvc.perform(post("/api/v1/webhooks/whatsapp/clinic-a-wa")
                        .header("X-Hub-Signature-256", hmacSha256(receiptPayload, appSecret))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(receiptPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusUpdates").value(3));

        String updatedStatus = jdbcTemplate.queryForObject(
                "SELECT status FROM messages WHERE id = ?::uuid", String.class, outboundMsgId
        );
        assertThat(updatedStatus).isEqualTo("READ");

        // 12. Provider failure handled gracefully without unhandled 500
        mockMvc.perform(post("/api/v1/tenants/" + tenantA + "/messaging/conversations/" + conversationId + "/messages")
                        .with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"messageType\":\"TEXT\",\"bodyText\":\"[SIMULATE_RETRYABLE_ERROR]\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.errorCode").value("MOCK_503"));

        // 13. Cross-tenant access rejected (403)
        mockMvc.perform(get("/api/v1/tenants/" + tenantA + "/messaging/channels").session(sessionB)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/tenants/" + tenantA + "/messaging/conversations").session(sessionB)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/tenants/" + tenantA + "/messaging/conversations/" + conversationId + "/messages").session(sessionB)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/tenants/" + tenantA + "/messaging/consents").session(sessionB)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/tenants/" + tenantA + "/messaging/summary").session(sessionB)).andExpect(status().isForbidden());

        // 14. Summary metrics match persisted records
        mockMvc.perform(get("/api/v1/tenants/" + tenantA + "/messaging/summary").session(sessionA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeChannels").value(1))
                .andExpect(jsonPath("$.openConversations").value(1))
                .andExpect(jsonPath("$.inboundMessages").value(3))
                .andExpect(jsonPath("$.outboundMessages").value(3))
                .andExpect(jsonPath("$.failedMessages").value(1))
                .andExpect(jsonPath("$.suppressedMarketingContacts").value(1))
                .andExpect(jsonPath("$.estimatedCostByCurrency[0].currency").value("INR"))
                .andExpect(jsonPath("$.estimatedCostByCurrency[0].totalMinor").value(86));
    }

    private String hmacSha256(String body, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] digest = mac.doFinal(body.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder("sha256=");
        for (byte b : digest) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    private String createTenant(MockHttpSession session, String name) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/tenants").with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        return readJson(res).get("id").asString();
    }

    private void registerUser(String email, String password, String fullName) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\",\"fullName\":\"" + fullName + "\"}"))
                .andExpect(status().isCreated());
    }

    private MockHttpSession login(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
