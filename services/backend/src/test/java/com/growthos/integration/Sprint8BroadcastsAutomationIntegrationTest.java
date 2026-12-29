package com.growthos.integration;

import com.growthos.campaign.api.BroadcastAgentPort;
import com.growthos.campaign.internal.DispatchWorker;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "growthos.dev-auth-enabled=false",
        "growthos.broadcast.live-enabled=false",
        "server.servlet.session.cookie.secure=false"
})
class Sprint8BroadcastsAutomationIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:pg17").asCompatibleSubstituteFor("postgres")
    )
            .withDatabaseName("growthos_test")
            .withUsername("growthos")
            .withPassword("growthos_test_pw");

    @BeforeAll
    static void setUtcTimezone() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DispatchWorker dispatchWorker;

    @Autowired
    private BroadcastAgentPort broadcastAgentPort;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void broadcastLifecycleConsentRecheckApprovalInvalidationConcurrentWorkersAndWorkflows() throws Exception {
        // 1. Setup Tenant A (Owner + Support Agent) and Tenant B (Owner)
        MockHttpSession ownerA = registerAndLogin("bc-owner-a@salon.in", "StrongPass!123", "Owner A");
        String tenantA = createTenant(ownerA, "Lotus Wellness A");
        String branchA = fetchFirstBranchId(ownerA, tenantA);

        MockHttpSession ownerB = registerAndLogin("bc-owner-b@salon.in", "StrongPass!123", "Owner B");
        String tenantB = createTenant(ownerB, "Other Wellness B");

        registerAndLogin("bc-support-a@salon.in", "StrongPass!123", "Support A");
        mockMvc.perform(post("/api/v1/tenants/{t}/memberships", tenantA).session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", "bc-support-a@salon.in", "roleCode", "SUPPORT_AGENT"))))
                .andExpect(status().isCreated());
        MockHttpSession supportA = login("bc-support-a@salon.in", "StrongPass!123");

        // 2. Runtime mode confirms live META_CLOUD sending is disabled by default
        mockMvc.perform(get("/api/v1/tenants/{t}/broadcast-runtime", tenantA).session(ownerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.liveSendingEnabled").value(false))
                .andExpect(jsonPath("$.mode").value("MOCK_ONLY_DEFAULT"));

        // 3. Create Mock WhatsApp channel + Approved Marketing template + Pending template
        String channelId = readField(mockMvc.perform(post("/api/v1/tenants/{t}/messaging/channels", tenantA)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "channelKey", "wa-mock-bc",
                                "provider", "MOCK_WHATSAPP",
                                "displayName", "Lotus Mock WA",
                                "phoneNumberId", "mock-phone-bc-1",
                                "displayPhone", "+919900000001",
                                "apiVersion", "v22.0",
                                "autoCreateLead", true
                        ))))
                .andExpect(status().isCreated()).andReturn(), "id");

        String approvedTpl = readField(mockMvc.perform(post("/api/v1/tenants/{t}/messaging/templates", tenantA)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "channelConnectionId", channelId,
                                "templateName", "festive_offer_2026",
                                "language", "en",
                                "category", "MARKETING",
                                "bodyTemplate", "Hi {{name}}, enjoy {{discount}}% off your next visit!",
                                "approvalStatus", "APPROVED",
                                "estimatedUnitCostMinor", 80,
                                "currency", "INR"
                        ))))
                .andExpect(status().isCreated()).andReturn(), "id");

        String pendingTpl = readField(mockMvc.perform(post("/api/v1/tenants/{t}/messaging/templates", tenantA)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "channelConnectionId", channelId,
                                "templateName", "unapproved_draft_tpl",
                                "language", "en",
                                "category", "MARKETING",
                                "bodyTemplate", "Not approved yet",
                                "approvalStatus", "PENDING",
                                "estimatedUnitCostMinor", 80,
                                "currency", "INR"
                        ))))
                .andExpect(status().isCreated()).andReturn(), "id");

        // 4. Create 4 customers: 2 consented (c1, c2), 1 will withdraw AFTER approval (c2), 1 no consent (c3), 1 no phone (c4)
        String c1 = createCustomer(ownerA, tenantA, "Asha", "+919811111101");
        String c2 = createCustomer(ownerA, tenantA, "Vikram", "+919811111102");
        String c3 = createCustomer(ownerA, tenantA, "Meera", "+919811111103");
        String c4 = createCustomer(ownerA, tenantA, "NoPhone", null);
        recordConsent(ownerA, tenantA, c1, "OPTED_IN");
        recordConsent(ownerA, tenantA, c2, "OPTED_IN");
        assertThat(c3).isNotBlank();
        assertThat(c4).isNotBlank();

        // 5. Saved audience segment rejects unknown filter key (no arbitrary SQL)
        mockMvc.perform(post("/api/v1/tenants/{t}/segments", tenantA).session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "name", "Bad Segment",
                                "filters", Map.of("sqlWhere", "1=1")
                        ))))
                .andExpect(status().isBadRequest());

        String segmentId = readField(mockMvc.perform(post("/api/v1/tenants/{t}/segments", tenantA)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "name", "Active Consented",
                                "description", "Active customers",
                                "filters", Map.of("customerStatus", "ACTIVE")
                        ))))
                .andExpect(status().isCreated()).andReturn(), "id");

        mockMvc.perform(post("/api/v1/tenants/{t}/segments/{s}/preview", tenantA, segmentId)
                        .session(ownerA).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalMatched").value(4))
                .andExpect(jsonPath("$.eligibleCount").value(2))
                .andExpect(jsonPath("$.excludedNoConsent").value(1))
                .andExpect(jsonPath("$.excludedNoPhone").value(1))
                .andExpect(jsonPath("$.estimatedCostMinor").value(160));

        // 6. Unapproved template rejected when creating broadcast draft
        mockMvc.perform(post("/api/v1/tenants/{t}/broadcasts", tenantA).session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "name", "Should Fail Draft",
                                "segmentId", segmentId,
                                "channelConnectionId", channelId,
                                "templateId", pendingTpl
                        ))))
                .andExpect(status().isConflict());

        // 7. Create valid broadcast draft & verify cross-tenant 403
        String campaignId = readField(mockMvc.perform(post("/api/v1/tenants/{t}/broadcasts", tenantA)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "name", "Diwali Glow Offer",
                                "description", "Consent-based festive broadcast",
                                "segmentId", segmentId,
                                "channelConnectionId", channelId,
                                "templateId", approvedTpl,
                                "templateParams", Map.of("name", "Valued Guest", "discount", "20"),
                                "maxRecipients", 10,
                                "rateLimitPerMinute", 20,
                                "spendingLimitMinor", 500,
                                "currency", "INR"
                        ))))
                .andExpect(status().isCreated()).andReturn(), "id");

        // Cross-tenant isolation check
        mockMvc.perform(get("/api/v1/tenants/{t}/broadcasts/{id}", tenantA, campaignId).session(ownerB))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/tenants/{t}/broadcasts/{id}", tenantB, campaignId).session(ownerB))
                .andExpect(status().isNotFound());

        // Spending limit enforcement on submit (lower limit to 50 < 160)
        mockMvc.perform(patch("/api/v1/tenants/{t}/broadcasts/{id}", tenantA, campaignId)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("spendingLimitMinor", 50))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/tenants/{t}/broadcasts/{id}/submit", tenantA, campaignId)
                        .session(ownerA).with(csrf()))
                .andExpect(status().isConflict());

        // Raise spending limit to 500, submit, test support agent RBAC denial (403)
        mockMvc.perform(patch("/api/v1/tenants/{t}/broadcasts/{id}", tenantA, campaignId)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("spendingLimitMinor", 500))))
                .andExpect(status().isOk());

        String approval1 = readField(mockMvc.perform(post("/api/v1/tenants/{t}/broadcasts/{id}/submit", tenantA, campaignId)
                        .session(ownerA).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn(), "id");

        mockMvc.perform(post("/api/v1/tenants/{t}/broadcasts/{id}/approve", tenantA, campaignId)
                        .session(supportA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("approvalId", approval1, "approve", true))))
                .andExpect(status().isForbidden());

        // Approve snapshot #1
        mockMvc.perform(post("/api/v1/tenants/{t}/broadcasts/{id}/approve", tenantA, campaignId)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("approvalId", approval1, "approve", true, "note", "Looks great"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        // Replay blocked!
        mockMvc.perform(post("/api/v1/tenants/{t}/broadcasts/{id}/approve", tenantA, campaignId)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("approvalId", approval1, "approve", true))))
                .andExpect(status().isConflict());

        // 8. Editing campaign after approval MUST invalidate approval and reset to DRAFT
        mockMvc.perform(patch("/api/v1/tenants/{t}/broadcasts/{id}", tenantA, campaignId)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", "Diwali Glow Offer v2"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.approvalSnapshotSha256").doesNotExist());

        // Re-submit & re-approve
        String approval2 = readField(mockMvc.perform(post("/api/v1/tenants/{t}/broadcasts/{id}/submit", tenantA, campaignId)
                        .session(ownerA).with(csrf()))
                .andExpect(status().isOk()).andReturn(), "id");
        mockMvc.perform(post("/api/v1/tenants/{t}/broadcasts/{id}/approve", tenantA, campaignId)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("approvalId", approval2, "approve", true))))
                .andExpect(status().isOk());

        // Schedule campaign (enqueues c1 and c2 while both consented)
        mockMvc.perform(post("/api/v1/tenants/{t}/broadcasts/{id}/schedule", tenantA, campaignId)
                        .session(ownerA).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SCHEDULED"));

        // 9. CRITICAL SAFEGUARD: Register workflow on CONSENT_WITHDRAWN, THEN withdraw c2's consent AFTER scheduling & BEFORE dispatch!
        String wfConsentId = readField(mockMvc.perform(post("/api/v1/tenants/{t}/workflows", tenantA)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "name", "Opt-Out Audit Workflow",
                                "triggerEvent", "CONSENT_WITHDRAWN",
                                "actions", List.of(
                                        Map.of("type", "RECORD_ACTIVITY", "note", "Customer opted out"),
                                        Map.of("type", "CREATE_TASK", "note", "Confirm suppression list")
                                )
                        ))))
                .andExpect(status().isCreated()).andReturn(), "id");

        // Reject arbitrary unsupported workflow action type
        mockMvc.perform(post("/api/v1/tenants/{t}/workflows", tenantA).session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "name", "Unsafe Workflow",
                                "triggerEvent", "LEAD_CREATED",
                                "actions", List.of(Map.of("type", "EXEC_SHELL"))
                        ))))
                .andExpect(status().isBadRequest());

        recordConsent(ownerA, tenantA, c2, "OPTED_OUT");

        // 10. Run 2 concurrent DispatchWorker threads using FOR UPDATE SKIP LOCKED
        UUID tUuid = UUID.fromString(tenantA);
        UUID cUuid = UUID.fromString(campaignId);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Callable<Integer>> tasks = List.of(
                () -> dispatchWorker.executeBatchForCampaign(tUuid, cUuid, "worker-1", 10).claimed(),
                () -> dispatchWorker.executeBatchForCampaign(tUuid, cUuid, "worker-2", 10).claimed()
        );
        List<Future<Integer>> futures = pool.invokeAll(tasks);
        pool.shutdown();
        int totalClaimed = 0;
        for (Future<Integer> f : futures) {
            totalClaimed += f.get();
        }
        // Exactly 2 durable jobs existed (c1 & c2) — concurrent workers must claim each job AT MOST ONCE!
        assertThat(totalClaimed).isEqualTo(2);

        // 11. Verify analytics: c1 SENT (80 INR minor), c2 SKIPPED_CONSENT_WITHDRAWN, c3 SKIPPED_CONSENT, c4 SKIPPED_NO_PHONE
        mockMvc.perform(get("/api/v1/tenants/{t}/broadcasts/{id}/analytics", tenantA, campaignId).session(ownerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.sent").value(1))
                .andExpect(jsonPath("$.skippedConsent").value(2))
                .andExpect(jsonPath("$.skippedNoPhone").value(1))
                .andExpect(jsonPath("$.committedCostMinor").value(80))
                .andExpect(jsonPath("$.deadLetterCount").value(0));

        // Ensure c2 NEVER got a message persisted in messages table
        Integer messagesForCampaign = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM messages WHERE tenant_id = ? AND idempotency_key LIKE ?",
                Integer.class, tUuid, "broadcast:" + campaignId + ":%"
        );
        assertThat(messagesForCampaign).isEqualTo(1);

        // 12. Verify CONSENT_WITHDRAWN workflow executed post-commit with 2 deterministic steps
        MvcResult execRes = mockMvc.perform(get("/api/v1/tenants/{t}/workflow-executions", tenantA).session(ownerA))
                .andExpect(status().isOk()).andReturn();
        JsonNode execs = json.readTree(execRes.getResponse().getContentAsString());
        assertThat(execs.isArray()).isTrue();
        assertThat(execs.size()).isGreaterThanOrEqualTo(1);
        String firstExecId = execs.get(0).get("id").asString();
        assertThat(execs.get(0).get("workflowId").asString()).isEqualTo(wfConsentId);
        assertThat(execs.get(0).get("status").asString()).isEqualTo("SUCCEEDED");

        mockMvc.perform(get("/api/v1/tenants/{t}/workflow-executions/{e}/steps", tenantA, firstExecId).session(ownerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // 13. Manual workflow trigger works cleanly
        mockMvc.perform(post("/api/v1/tenants/{t}/workflows/{w}/trigger", tenantA, wfConsentId)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("sourceRef", "manual-check"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));

        // 14. Verify BroadcastAgentPort creates DRAFT only (never bypasses approval!)
        UUID ownerUserId = jdbcTemplate.queryForObject(
                "SELECT id FROM users WHERE email = ?", UUID.class, "bc-owner-a@salon.in"
        );
        BroadcastAgentPort.PreparedDraft agentDraft = broadcastAgentPort.prepareCampaignDraft(
                tUuid, ownerUserId, "AI Prepared Offer", UUID.fromString(segmentId),
                UUID.fromString(channelId), UUID.fromString(approvedTpl), Map.of("name", "Guest", "discount", "10")
        );
        assertThat(agentDraft.status()).isEqualTo("DRAFT");

        // 15. Verify live META_CLOUD sending is hard-blocked into dead-letter when live-enabled=false
        String liveChannelId = readField(mockMvc.perform(post("/api/v1/tenants/{t}/messaging/channels", tenantA)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "channelKey", "wa-meta-blocked",
                                "provider", "META_CLOUD",
                                "displayName", "Blocked Meta WA",
                                "phoneNumberId", "meta-phone-99",
                                "apiVersion", "v22.0",
                                "accessToken", "TEST_ONLY_FAKE_META_TOKEN",
                                "appSecret", "TEST_ONLY_FAKE_APP_SECRET",
                                "autoCreateLead", false
                        ))))
                .andExpect(status().isCreated()).andReturn(), "id");

        String liveTplId = readField(mockMvc.perform(post("/api/v1/tenants/{t}/messaging/templates", tenantA)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "channelConnectionId", liveChannelId,
                                "templateName", "meta_blocked_tpl",
                                "language", "en",
                                "category", "MARKETING",
                                "bodyTemplate", "Should be blocked",
                                "approvalStatus", "APPROVED",
                                "estimatedUnitCostMinor", 80,
                                "currency", "INR"
                        ))))
                .andExpect(status().isCreated()).andReturn(), "id");

        String blockedCampaignId = readField(mockMvc.perform(post("/api/v1/tenants/{t}/broadcasts", tenantA)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "name", "Blocked Live Campaign",
                                "segmentId", segmentId,
                                "channelConnectionId", liveChannelId,
                                "templateId", liveTplId,
                                "spendingLimitMinor", 500
                        ))))
                .andExpect(status().isCreated()).andReturn(), "id");
        String bApp = readField(mockMvc.perform(post("/api/v1/tenants/{t}/broadcasts/{id}/submit", tenantA, blockedCampaignId)
                        .session(ownerA).with(csrf()))
                .andExpect(status().isOk()).andReturn(), "id");
        mockMvc.perform(post("/api/v1/tenants/{t}/broadcasts/{id}/approve", tenantA, blockedCampaignId)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("approvalId", bApp, "approve", true))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/tenants/{t}/broadcasts/{id}/schedule", tenantA, blockedCampaignId)
                        .session(ownerA).with(csrf()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/tenants/{t}/broadcasts/{id}/dispatch-now", tenantA, blockedCampaignId)
                        .session(ownerA).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sent").value(0))
                .andExpect(jsonPath("$.deadLettered").value(1));

        // Dead-letter queue records the failure & manager can resolve it
        MvcResult dlqRes = mockMvc.perform(get("/api/v1/tenants/{t}/dead-letters", tenantA).session(ownerA))
                .andExpect(status().isOk()).andReturn();
        JsonNode dlq = json.readTree(dlqRes.getResponse().getContentAsString());
        assertThat(dlq.size()).isEqualTo(1);
        assertThat(dlq.get(0).get("reasonCode").asString()).isEqualTo("LIVE_SEND_DISABLED");
        String dlqId = dlq.get(0).get("id").asString();

        mockMvc.perform(post("/api/v1/tenants/{t}/dead-letters/{d}/resolve", tenantA, dlqId)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("note", "Expected: live sending disabled"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resolved").value(true));

        assertThat(branchA).isNotBlank();
    }

    private MockHttpSession registerAndLogin(String email, String password, String fullName) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", password, "fullName", fullName))))
                .andExpect(status().isCreated());
        return login(email, password);
    }

    private MockHttpSession login(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk()).andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    private String createTenant(MockHttpSession session, String name) throws Exception {
        return readField(mockMvc.perform(post("/api/v1/tenants").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "name", name, "businessCategory", "Wellness",
                                "defaultTimezone", "Asia/Kolkata", "defaultCurrency", "INR"
                        ))))
                .andExpect(status().isCreated()).andReturn(), "id");
    }

    private String fetchFirstBranchId(MockHttpSession session, String tenantId) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/v1/tenants/{t}/branches", tenantId).session(session))
                .andExpect(status().isOk()).andReturn();
        return json.readTree(res.getResponse().getContentAsString()).get(0).get("id").asString();
    }

    private String createCustomer(MockHttpSession session, String tenantId, String firstName, String phone) throws Exception {
        Map<String, Object> body = phone == null
                ? Map.of("firstName", firstName)
                : Map.of("firstName", firstName, "phone", phone);
        return readField(mockMvc.perform(post("/api/v1/tenants/{t}/crm/customers", tenantId).session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn(), "id");
    }

    private void recordConsent(MockHttpSession session, String tenantId, String customerId, String status) throws Exception {
        mockMvc.perform(post("/api/v1/tenants/{t}/messaging/consents", tenantId).session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "customerId", customerId,
                                "channel", "WHATSAPP",
                                "category", "MARKETING",
                                "status", status,
                                "source", "TEST_VERIFICATION",
                                "evidenceNote", "Sprint 8 integration test"
                        ))))
                .andExpect(status().isCreated());
    }

    private String readField(MvcResult result, String field) throws Exception {
        return json.readTree(result.getResponse().getContentAsString()).get(field).asString();
    }
}
