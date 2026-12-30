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
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies EC-015 (ambiguous provider timeout), EC-020 (worker crash / stale PROCESSING lease recovery),
 * and EC-035 (durable queued jobs surviving restart with consent recheck and zero duplicate sends).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "growthos.dev-auth-enabled=false",
        "growthos.broadcast.live-enabled=false",
        "growthos.ads.live-enabled=false",
        "growthos.rate-limit.enabled=true",
        "growthos.rate-limit.auth-per-minute=60",
        "growthos.rate-limit.api-per-minute=600",
        "server.servlet.session.cookie.secure=false"
})
class BroadcastReliabilityIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:pg17").asCompatibleSubstituteFor("postgres")
    )
            .withDatabaseName("growthos_rel_test")
            .withUsername("growthos")
            .withPassword("growthos_rel_pw");

    @BeforeAll
    static void setUtcTimezone() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void ec015AmbiguousProviderTimeoutNeverRetriesBlindlyAndPreservesMessageLink() throws Exception {
        MockHttpSession owner = registerAndLogin("rel-ec15@growthos.local", "StrongPass!123", "Rel Owner 15");
        String tenantId = createTenant(owner, "Timeout Salon");
        String channelId = createMockChannel(owner, tenantId, "rel-ch-15", "88800112215");
        String customerId = createOptedInCustomer(owner, tenantId, "Riya", "+919877700015");
        String templateId = createApprovedTemplate(owner, tenantId, channelId, "timeout_tpl",
                "Hi {{name}} [SIMULATE_AMBIGUOUS_TIMEOUT]");
        String campaignId = scheduleApprovedCampaign(owner, tenantId, channelId, templateId, "Timeout Campaign");

        // First dispatch hits ambiguous provider timeout -> PENDING_RECONCILIATION, 0 retries, messageId preserved
        mockMvc.perform(post("/api/v1/tenants/{t}/broadcasts/{c}/dispatch-now?batchSize=10", tenantId, campaignId)
                        .session(owner).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.claimed").value(1))
                .andExpect(jsonPath("$.sent").value(0))
                .andExpect(jsonPath("$.retried").value(0))
                .andExpect(jsonPath("$.pendingReconciliation").value(1));

        UUID tid = UUID.fromString(tenantId);
        UUID cid = UUID.fromString(campaignId);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM dispatch_jobs WHERE tenant_id = ? AND campaign_id = ?", String.class, tid, cid
        )).isEqualTo("PENDING_RECONCILIATION");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM broadcast_recipients WHERE tenant_id = ? AND campaign_id = ?", String.class, tid, cid
        )).isEqualTo("PENDING_RECONCILIATION");
        UUID linkedMessageId = jdbcTemplate.queryForObject(
                "SELECT message_id FROM broadcast_recipients WHERE tenant_id = ? AND campaign_id = ?", UUID.class, tid, cid
        );
        assertThat(linkedMessageId).isNotNull();

        // Campaign must NOT prematurely mark COMPLETED while reconciliation is open
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM broadcast_campaigns WHERE tenant_id = ? AND id = ?", String.class, tid, cid
        )).isEqualTo("RUNNING");

        // Second dispatch attempt MUST NOT reclaim or blindly resend the ambiguous job
        mockMvc.perform(post("/api/v1/tenants/{t}/broadcasts/{c}/dispatch-now?batchSize=10", tenantId, campaignId)
                        .session(owner).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.claimed").value(0))
                .andExpect(jsonPath("$.sent").value(0));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM messages WHERE tenant_id = ? AND direction = 'OUTBOUND'", Integer.class, tid
        )).isEqualTo(1);
    }

    @Test
    void ec020AndEc035WorkerCrashStaleLockMovesToReconciliationWhileQueuedJobsResumeSafely() throws Exception {
        MockHttpSession owner = registerAndLogin("rel-ec20@growthos.local", "StrongPass!123", "Rel Owner 20");
        String tenantId = createTenant(owner, "Recovery Salon");
        String channelId = createMockChannel(owner, tenantId, "rel-ch-20", "88800112220");
        String custCrashed = createOptedInCustomer(owner, tenantId, "Aarav", "+919877700021");
        String custHealthy = createOptedInCustomer(owner, tenantId, "Meera", "+919877700022");
        String custOptedOut = createOptedInCustomer(owner, tenantId, "Kabir", "+919877700023");
        String templateId = createApprovedTemplate(owner, tenantId, channelId, "recovery_tpl",
                "Hello {{name}}, your appointment slot is open!");
        String campaignId = scheduleApprovedCampaign(owner, tenantId, channelId, templateId, "Recovery Campaign");

        UUID tid = UUID.fromString(tenantId);
        UUID cid = UUID.fromString(campaignId);

        // Simulate EC-020: Worker A claimed Aarav's job 10 minutes ago and was killed (SIGKILL) while PROCESSING
        jdbcTemplate.update("""
                UPDATE dispatch_jobs
                SET status = 'PROCESSING', attempt_count = 1, locked_by = 'crashed-worker-1', locked_at = NOW() - INTERVAL '10 minutes'
                WHERE tenant_id = ? AND campaign_id = ?
                  AND recipient_id = (SELECT id FROM broadcast_recipients WHERE tenant_id = ? AND campaign_id = ? AND customer_id = ?)
                """, tid, cid, tid, cid, UUID.fromString(custCrashed));

        // Simulate EC-035: Kabir withdrew consent while job sat queued prior to restart
        mockMvc.perform(post("/api/v1/tenants/{t}/messaging/consents", tenantId)
                        .session(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "customerId", custOptedOut, "channel", "WHATSAPP",
                                "category", "MARKETING", "status", "OPTED_OUT",
                                "source", "MANUAL_ADMIN", "evidenceNote", "Opted out before restart"
                        ))))
                .andExpect(status().isCreated());

        // Recovery worker runs after restart:
        // - Aarav (stale PROCESSING) -> PENDING_RECONCILIATION (never auto-retried!)
        // - Meera (PENDING, consented) -> SENT once
        // - Kabir (PENDING, opted out) -> SKIPPED_CONSENT_WITHDRAWN
        mockMvc.perform(post("/api/v1/tenants/{t}/broadcasts/{c}/dispatch-now?batchSize=10", tenantId, campaignId)
                        .session(owner).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.claimed").value(2))
                .andExpect(jsonPath("$.sent").value(1))
                .andExpect(jsonPath("$.skippedConsent").value(1))
                .andExpect(jsonPath("$.pendingReconciliation").value(1));

        // Verify per-recipient invariants
        assertThat(recipientStatus(tid, cid, custCrashed)).isEqualTo("PENDING_RECONCILIATION");
        assertThat(recipientStatus(tid, cid, custHealthy)).isEqualTo("SENT");
        assertThat(recipientStatus(tid, cid, custOptedOut)).isEqualTo("SKIPPED_CONSENT_WITHDRAWN");

        // Verify WORKER_LOST attempt and security audit event recorded
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM dispatch_attempts WHERE tenant_id = ? AND outcome = 'WORKER_LOST'",
                Integer.class, tid
        )).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_logs WHERE tenant_id = ? AND action = 'BROADCAST_STALE_JOB_RECOVERED'",
                Integer.class, tid
        )).isEqualTo(1);

        // Exactly ONE outbound message sent (Meera only; zero duplicate sends!)
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM messages WHERE tenant_id = ? AND direction = 'OUTBOUND'",
                Integer.class, tid
        )).isEqualTo(1);
    }

    private String recipientStatus(UUID tid, UUID cid, String customerId) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM broadcast_recipients WHERE tenant_id = ? AND campaign_id = ? AND customer_id = ?",
                String.class, tid, cid, UUID.fromString(customerId)
        );
    }

    private String createMockChannel(MockHttpSession session, String tenantId, String key, String phoneId) throws Exception {
        return readField(mockMvc.perform(post("/api/v1/tenants/{t}/messaging/channels", tenantId)
                        .session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "channelKey", key, "displayName", "Rel Mock WA", "provider", "MOCK_WHATSAPP",
                                "phoneNumberId", phoneId, "displayPhone", "+919800000099",
                                "verifyToken", "rel-verify", "appSecret", "mock-app-sec-0000"
                        ))))
                .andExpect(status().isCreated()).andReturn(), "id");
    }

    private String createOptedInCustomer(MockHttpSession session, String tenantId, String firstName, String phone) throws Exception {
        String cid = readField(mockMvc.perform(post("/api/v1/tenants/{t}/crm/customers", tenantId)
                        .session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("firstName", firstName, "phone", phone))))
                .andExpect(status().isCreated()).andReturn(), "id");
        mockMvc.perform(post("/api/v1/tenants/{t}/messaging/consents", tenantId)
                        .session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "customerId", cid, "channel", "WHATSAPP",
                                "category", "MARKETING", "status", "OPTED_IN",
                                "source", "WEB_FORM", "evidenceNote", "Consent for reliability test"
                        ))))
                .andExpect(status().isCreated());
        return cid;
    }

    private String createApprovedTemplate(MockHttpSession session, String tenantId, String channelId, String name, String body) throws Exception {
        return readField(mockMvc.perform(post("/api/v1/tenants/{t}/messaging/templates", tenantId)
                        .session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "channelConnectionId", channelId, "templateName", name,
                                "language", "en", "category", "MARKETING",
                                "bodyTemplate", body, "approvalStatus", "APPROVED",
                                "estimatedUnitCostMinor", 80, "currency", "INR"
                        ))))
                .andExpect(status().isCreated()).andReturn(), "id");
    }

    private String scheduleApprovedCampaign(MockHttpSession session, String tenantId, String channelId, String templateId, String name) throws Exception {
        String segId = readField(mockMvc.perform(post("/api/v1/tenants/{t}/segments", tenantId)
                        .session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", "All Consented " + name, "filters", Map.of()))))
                .andExpect(status().isCreated()).andReturn(), "id");
        String campId = readField(mockMvc.perform(post("/api/v1/tenants/{t}/broadcasts", tenantId)
                        .session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "name", name, "segmentId", segId, "channelConnectionId", channelId,
                                "templateId", templateId, "templateParams", Map.of("name", "Guest"),
                                "maxRecipients", 100, "rateLimitPerMinute", 60,
                                "spendingLimitMinor", 50000, "currency", "INR"
                        ))))
                .andExpect(status().isCreated()).andReturn(), "id");
        String approvalId = readField(mockMvc.perform(post("/api/v1/tenants/{t}/broadcasts/{c}/submit", tenantId, campId)
                        .session(session).with(csrf()))
                .andExpect(status().isOk()).andReturn(), "id");
        mockMvc.perform(post("/api/v1/tenants/{t}/broadcasts/{c}/approve", tenantId, campId)
                        .session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("approvalId", approvalId, "approve", true, "note", "OK"))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/tenants/{t}/broadcasts/{c}/schedule", tenantId, campId)
                        .session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("scheduledAt", Instant.now().minusSeconds(5).toString()))))
                .andExpect(status().isOk());
        return campId;
    }

    private MockHttpSession registerAndLogin(String email, String password, String fullName) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", password, "fullName", fullName))))
                .andExpect(status().isCreated());
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk()).andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    private String createTenant(MockHttpSession session, String name) throws Exception {
        return readField(mockMvc.perform(post("/api/v1/tenants").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "name", name, "businessCategory", "Salon",
                                "defaultTimezone", "Asia/Kolkata", "defaultCurrency", "INR"
                        ))))
                .andExpect(status().isCreated()).andReturn(), "id");
    }

    private String readField(MvcResult res, String field) throws Exception {
        return json.readTree(res.getResponse().getContentAsString()).path(field).asString();
    }
}
