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
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "growthos.dev-auth-enabled=false",
        "growthos.ai-enabled=true",
        "growthos.ai-provider=mock",
        "growthos.broadcast.live-enabled=false",
        "growthos.ads.live-enabled=false",
        "growthos.rate-limit.enabled=true",
        "growthos.rate-limit.auth-per-minute=60",
        "growthos.rate-limit.api-per-minute=600",
        "server.servlet.session.cookie.secure=false"
})
class EdgeCaseRecoverySecurityIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:pg17").asCompatibleSubstituteFor("postgres")
    )
            .withDatabaseName("growthos_ec_test")
            .withUsername("growthos")
            .withPassword("growthos_ec_pw");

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
    void ec038BoundaryMalformedJsonInvalidUuidCurrencyNegativeValueAndPagination() throws Exception {
        MockHttpSession owner = registerAndLogin("ec-bound@growthos.local", "StrongPass!123", "Boundary Owner");
        String tenantId = createTenant(owner, "Boundary Salon");

        // Malformed JSON -> 400 (not 500)
        MvcResult badJson = mockMvc.perform(post("/api/v1/tenants/{t}/crm/customers", tenantId)
                        .session(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\": broken"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andReturn();
        assertThat(badJson.getResponse().getContentAsString()).doesNotContain("Exception", "java.lang", "StackTrace");

        // Invalid UUID path variable -> 400 (not 500)
        mockMvc.perform(get("/api/v1/tenants/{t}/crm/customers", "not-a-valid-uuid").session(owner))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // Invalid currency & negative estimated lead value -> 400
        mockMvc.perform(post("/api/v1/tenants/{t}/crm/leads", tenantId)
                        .session(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "title", "Bad Currency Lead", "currency", "INVALID", "estimatedValue", 100
                        ))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/tenants/{t}/crm/leads", tenantId)
                        .session(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "title", "Negative Lead", "currency", "INR", "estimatedValue", -500
                        ))))
                .andExpect(status().isBadRequest());

        // Extreme pagination clamped safely -> 200
        mockMvc.perform(get("/api/v1/tenants/{t}/crm/customers?page=-10&size=99999", tenantId).session(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0));
    }

    @Test
    void ec006Ec008Ec009MemberRevocationInactiveAssigneeAndArchivedCustomer() throws Exception {
        MockHttpSession owner = registerAndLogin("ec-sec-owner@growthos.local", "StrongPass!123", "Sec Owner");
        String tenantId = createTenant(owner, "Revocation Salon");
        MockHttpSession agent = registerAndLogin("ec-sec-agent@growthos.local", "StrongPass!123", "Sales Agent");
        String agentUserId = readField(mockMvc.perform(get("/api/v1/auth/me").session(agent))
                .andExpect(status().isOk()).andReturn(), "id");

        String membershipId = readField(mockMvc.perform(post("/api/v1/tenants/{t}/memberships", tenantId)
                        .session(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", "ec-sec-agent@growthos.local", "roleCode", "SALES_AGENT"))))
                .andExpect(status().isCreated()).andReturn(), "id");

        // Agent can read CRM while active
        mockMvc.perform(get("/api/v1/tenants/{t}/crm/customers", tenantId).session(agent))
                .andExpect(status().isOk());

        // Revoke membership -> subsequent request rejected immediately (EC-006)
        mockMvc.perform(patch("/api/v1/tenants/{t}/memberships/{m}", tenantId, membershipId)
                        .session(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("status", "REVOKED"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/tenants/{t}/crm/customers", tenantId).session(agent))
                .andExpect(status().isForbidden());

        // Assigning lead to suspended member rejected (EC-009)
        String leadId = readField(mockMvc.perform(post("/api/v1/tenants/{t}/crm/leads", tenantId)
                        .session(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("title", "Unassigned Lead"))))
                .andExpect(status().isCreated()).andReturn(), "id");

        int assignStatus = mockMvc.perform(patch("/api/v1/tenants/{t}/crm/leads/{l}/assign", tenantId, leadId)
                        .session(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("assigneeUserId", agentUserId))))
                .andReturn().getResponse().getStatus();
        assertThat(assignStatus).isIn(400, 403, 404, 409);

        // Linking a new lead to an archived customer rejected (EC-008)
        String customerId = readField(mockMvc.perform(post("/api/v1/tenants/{t}/crm/customers", tenantId)
                        .session(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("firstName", "Archived", "phone", "+919811122233"))))
                .andExpect(status().isCreated()).andReturn(), "id");

        mockMvc.perform(post("/api/v1/tenants/{t}/crm/customers/{c}/archive", tenantId, customerId)
                        .session(owner).with(csrf()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/tenants/{t}/crm/leads", tenantId)
                        .session(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("title", "Ghost Customer Lead", "customerId", customerId))))
                .andExpect(status().isConflict());
    }

    @Test
    void ec007ConcurrentDuplicateCustomerCreationCreatesExactlyOneActiveRecord() throws Exception {
        MockHttpSession owner = registerAndLogin("ec-crm-race@growthos.local", "StrongPass!123", "Race Owner");
        String tenantId = createTenant(owner, "CRM Race Salon");
        String body = json.writeValueAsString(Map.of("firstName", "Dup", "phone", "+919822233344"));

        List<Integer> statuses = runConcurrently(2, () -> mockMvc.perform(post("/api/v1/tenants/{t}/crm/customers", tenantId)
                        .session(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn().getResponse().getStatus());

        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM customers WHERE tenant_id = ? AND phone = '+919822233344' AND archived_at IS NULL",
                Integer.class, UUID.fromString(tenantId)
        );
        assertThat(count).isEqualTo(1);
    }

    @Test
    void ec012OutOfOrderWhatsAppDeliveryReceiptsNeverRegressMessageStatus() throws Exception {
        MockHttpSession owner = registerAndLogin("ec-wa-order@growthos.local", "StrongPass!123", "WA Owner");
        String tenantId = createTenant(owner, "WA Order Salon");
        String channelKey = "ec-wa-ch-" + UUID.randomUUID().toString().substring(0, 8);
        String appSecret = "ec_test_app_secret_123456";

        String channelId = readField(mockMvc.perform(post("/api/v1/tenants/{t}/messaging/channels", tenantId)
                        .session(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "channelKey", channelKey,
                                "displayName", "EC Mock WA",
                                "provider", "MOCK_WHATSAPP",
                                "phoneNumberId", "55500112233",
                                "displayPhone", "+919800001122",
                                "verifyToken", "ec-verify-token",
                                "appSecret", appSecret
                        ))))
                .andExpect(status().isCreated()).andReturn(), "id");

        // Create inbound message -> opens 24h window
        MvcResult inRes = mockMvc.perform(post("/api/v1/tenants/{t}/messaging/channels/{c}/simulate-inbound", tenantId, channelId)
                        .session(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "fromPhone", "+919844455566", "senderName", "Order Check", "textBody", "Hello"
                        ))))
                .andExpect(status().isCreated()).andReturn();
        String conversationId = readField(inRes, "conversationId");

        // Send outbound message
        MvcResult outRes = mockMvc.perform(post("/api/v1/tenants/{t}/messaging/conversations/{conv}/messages", tenantId, conversationId)
                        .session(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "messageType", "TEXT", "category", "SERVICE", "bodyText", "Hi there!"
                        ))))
                .andExpect(status().isCreated()).andReturn();
        String providerMsgId = readField(outRes, "providerMessageId");
        String msgId = readField(outRes, "id");

        // Deliver out-of-order receipts: READ -> DELIVERED -> SENT -> FAILED
        for (String st : List.of("read", "delivered", "sent", "failed")) {
            String payload = json.writeValueAsString(Map.of(
                    "entry", List.of(Map.of(
                            "changes", List.of(Map.of(
                                    "value", Map.of(
                                            "metadata", Map.of("phone_number_id", "55500112233"),
                                            "statuses", List.of(Map.of("id", providerMsgId, "status", st))
                                    )
                            ))
                    ))
            ));
            byte[] raw = payload.getBytes(StandardCharsets.UTF_8);
            String sig = "sha256=" + hmacSha256Hex(raw, appSecret);
            mockMvc.perform(post("/api/v1/webhooks/whatsapp/{key}", channelKey)
                            .header("X-Hub-Signature-256", sig)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(raw))
                    .andExpect(status().isOk());
        }

        String finalStatus = jdbcTemplate.queryForObject(
                "SELECT status FROM messages WHERE tenant_id = ? AND id = ?",
                String.class, UUID.fromString(tenantId), UUID.fromString(msgId)
        );
        assertThat(finalStatus).isEqualTo("READ");
    }

    @Test
    void ec017Ec028Ec034ConcurrentBookingRescheduleAgentApprovalRaceAndRollback() throws Exception {
        MockHttpSession owner = registerAndLogin("ec-race@growthos.local", "StrongPass!123", "Race Owner");
        String tenantId = createTenant(owner, "Concurrency Studio");
        String branchId = readArrayFirstId(mockMvc.perform(get("/api/v1/tenants/{t}/branches", tenantId).session(owner))
                .andExpect(status().isOk()).andReturn());

        String customer1 = readField(mockMvc.perform(post("/api/v1/tenants/{t}/crm/customers", tenantId)
                        .session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("firstName", "C1", "phone", "+919855500001"))))
                .andExpect(status().isCreated()).andReturn(), "id");
        String customer2 = readField(mockMvc.perform(post("/api/v1/tenants/{t}/crm/customers", tenantId)
                        .session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("firstName", "C2", "phone", "+919855500002"))))
                .andExpect(status().isCreated()).andReturn(), "id");

        String catId = readField(mockMvc.perform(post("/api/v1/tenants/{t}/service-categories", tenantId)
                        .session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", "Hair"))))
                .andExpect(status().isCreated()).andReturn(), "id");
        String serviceId = readField(mockMvc.perform(post("/api/v1/tenants/{t}/services", tenantId)
                        .session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "categoryId", catId, "name", "Haircut Pro", "durationMinutes", 30,
                                "bufferMinutes", 0, "priceMinorUnits", 60000, "currency", "INR",
                                "branchIds", List.of(branchId)
                        ))))
                .andExpect(status().isCreated()).andReturn(), "id");
        String resourceId = readField(mockMvc.perform(post("/api/v1/tenants/{t}/resources", tenantId)
                        .session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("branchId", branchId, "name", "Stylist Z", "serviceIds", List.of(serviceId)))))
                .andExpect(status().isCreated()).andReturn(), "id");

        LocalDate tomorrow = LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(1);
        int dow = tomorrow.getDayOfWeek().getValue();
        mockMvc.perform(put("/api/v1/tenants/{t}/branches/{b}/hours", tenantId, branchId)
                        .session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(List.of(Map.of("dayOfWeek", dow, "openTime", "09:00:00", "closeTime", "20:00:00", "closed", false)))))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/tenants/{t}/resources/{r}/availability", tenantId, resourceId)
                        .session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(List.of(Map.of("dayOfWeek", dow, "startTime", "10:00:00", "endTime", "19:00:00", "slotIntervalMinutes", 30)))))
                .andExpect(status().isOk());

        MvcResult slotsRes = mockMvc.perform(get("/api/v1/tenants/{t}/availability?branchId={b}&serviceId={s}&date={d}",
                        tenantId, branchId, serviceId, tomorrow).session(owner))
                .andExpect(status().isOk()).andReturn();
        JsonNode slots = json.readTree(slotsRes.getResponse().getContentAsString());
        String slot0 = slots.get(0).path("startAt").asString();
        String slot1 = slots.get(1).path("startAt").asString();

        // Create booking on slot0
        String booking1 = readField(mockMvc.perform(post("/api/v1/tenants/{t}/bookings", tenantId)
                        .session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "branchId", branchId, "customerId", customer1, "serviceId", serviceId,
                                "resourceId", resourceId, "startAt", slot0
                        ))))
                .andExpect(status().isCreated()).andReturn(), "id");

        // EC-017: Race rescheduling booking1 -> slot1 against creating booking2 -> slot1
        List<Integer> raceStatuses = runTwoDistinctTasks(
                () -> mockMvc.perform(post("/api/v1/tenants/{t}/bookings/{bk}/reschedule", tenantId, booking1)
                                .session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                                .content(json.writeValueAsString(Map.of("newStartAt", slot1, "reason", "Race move"))))
                        .andReturn().getResponse().getStatus(),
                () -> mockMvc.perform(post("/api/v1/tenants/{t}/bookings", tenantId)
                                .session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                                .content(json.writeValueAsString(Map.of(
                                        "branchId", branchId, "customerId", customer2, "serviceId", serviceId,
                                        "resourceId", resourceId, "startAt", slot1
                                ))))
                        .andReturn().getResponse().getStatus()
        );
        assertThat(raceStatuses).anyMatch(s -> s == 200 || s == 201);
        assertThat(raceStatuses).contains(409);

        // EC-034: Failed booking outside hours leaves zero partial rows
        Integer bookingsBeforeFail = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM bookings WHERE tenant_id = ?", Integer.class, UUID.fromString(tenantId));
        mockMvc.perform(post("/api/v1/tenants/{t}/bookings", tenantId)
                        .session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "branchId", branchId, "customerId", customer2, "serviceId", serviceId,
                                "resourceId", resourceId, "startAt", tomorrow.atTime(23, 0).atZone(ZoneId.of("Asia/Kolkata")).toInstant().toString()
                        ))))
                .andExpect(status().isConflict());
        Integer bookingsAfterFail = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM bookings WHERE tenant_id = ?", Integer.class, UUID.fromString(tenantId));
        assertThat(bookingsAfterFail).isEqualTo(bookingsBeforeFail);

        // EC-028: Simultaneous Agent Approval Execution Race (protected by PESSIMISTIC_WRITE FOR UPDATE)
        String execPayload = json.writeValueAsString(Map.of(
                "agentKey", "booking-agent",
                "input", "I need a haircut appointment tomorrow evening.",
                "branchId", branchId,
                "customerId", customer2
        ));
        String approvalId = readField(mockMvc.perform(post("/api/v1/tenants/{t}/agents/execute", tenantId)
                        .session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(execPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("WAITING_FOR_APPROVAL"))
                .andReturn(), "pendingApprovalId");

        Integer beforeApproveBookings = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM bookings WHERE tenant_id = ?", Integer.class, UUID.fromString(tenantId));

        List<Integer> approvalStatuses = runConcurrently(2, () -> mockMvc.perform(
                        post("/api/v1/tenants/{t}/approvals/{a}/decision", tenantId, approvalId)
                                .session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                                .content(json.writeValueAsString(Map.of("decision", "APPROVE"))))
                .andReturn().getResponse().getStatus());

        assertThat(approvalStatuses).containsExactlyInAnyOrder(200, 409);
        Integer afterApproveBookings = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM bookings WHERE tenant_id = ?", Integer.class, UUID.fromString(tenantId));
        assertThat(afterApproveBookings).isEqualTo(beforeApproveBookings + 1);
    }

    @Test
    void ec033ConcurrentDashboardOptimisticLockingRejectsStaleUpdate() throws Exception {
        MockHttpSession owner = registerAndLogin("ec-dash-lock@growthos.local", "StrongPass!123", "Dash Owner");
        String tenantId = createTenant(owner, "Dash Lock Salon");

        MvcResult created = mockMvc.perform(post("/api/v1/tenants/{t}/dashboards", tenantId)
                        .session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", "Shared Ops", "visibility", "TENANT_SHARED"))))
                .andExpect(status().isCreated()).andReturn();
        String dashId = readField(created, "id");
        long initialVersion = json.readTree(created.getResponse().getContentAsString()).path("version").asLong();

        // Two concurrent updates carrying the same expectedVersion -> 1 wins (200), 1 rejected (409)
        List<Integer> statuses = runTwoDistinctTasks(
                () -> mockMvc.perform(patch("/api/v1/tenants/{t}/dashboards/{d}", tenantId, dashId)
                                .session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                                .content(json.writeValueAsString(Map.of("name", "Rename A", "expectedVersion", initialVersion))))
                        .andReturn().getResponse().getStatus(),
                () -> mockMvc.perform(patch("/api/v1/tenants/{t}/dashboards/{d}", tenantId, dashId)
                                .session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                                .content(json.writeValueAsString(Map.of("name", "Rename B", "expectedVersion", initialVersion))))
                        .andReturn().getResponse().getStatus()
        );
        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
    }

    @FunctionalInterface
    private interface ThrowingIntSupplier {
        int get() throws Exception;
    }

    private List<Integer> runConcurrently(int threads, ThrowingIntSupplier task) throws Exception {
        return runTwoDistinctTasks(task, task);
    }

    private List<Integer> runTwoDistinctTasks(ThrowingIntSupplier first, ThrowingIntSupplier second) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        try {
            Future<Integer> f1 = pool.submit(() -> {
                ready.countDown();
                go.await(5, TimeUnit.SECONDS);
                return first.get();
            });
            Future<Integer> f2 = pool.submit(() -> {
                ready.countDown();
                go.await(5, TimeUnit.SECONDS);
                return second.get();
            });
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            return List.of(f1.get(30, TimeUnit.SECONDS), f2.get(30, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
    }

    private MockHttpSession registerAndLogin(String email, String password, String fullName) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", password, "fullName", fullName))))
                .andExpect(status().isCreated());
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk()).andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    private String createTenant(MockHttpSession session, String name) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/tenants").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "name", name, "businessCategory", "Salon",
                                "defaultTimezone", "Asia/Kolkata", "defaultCurrency", "INR"
                        ))))
                .andExpect(status().isCreated()).andReturn();
        return readField(res, "id");
    }

    private String readField(MvcResult res, String field) throws Exception {
        return json.readTree(res.getResponse().getContentAsString()).path(field).asString();
    }

    private String readArrayFirstId(MvcResult res) throws Exception {
        return json.readTree(res.getResponse().getContentAsString()).get(0).path("id").asString();
    }

    private static String hmacSha256Hex(byte[] body, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(body));
    }
}
