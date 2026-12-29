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

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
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
        "server.servlet.session.cookie.secure=false"
})
class Sprint6ServicesBookingsIntegrationTest {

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

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void fullServiceCatalogueAvailabilityBookingConcurrencyAndNotificationWorkflow() throws Exception {
        // 1. Register & onboard two separate tenants
        MockHttpSession ownerA = registerAndLogin("booking-owner-a@clinic.in", "StrongPass!123", "Owner A");
        String tenantA = createTenant(ownerA, "Dental Clinic A");
        String branchA = fetchFirstBranchId(ownerA, tenantA);

        MockHttpSession ownerB = registerAndLogin("booking-owner-b@clinic.in", "StrongPass!123", "Owner B");
        String tenantB = createTenant(ownerB, "Salon B");
        String branchB = fetchFirstBranchId(ownerB, tenantB);

        // Register a support agent under Tenant A for RBAC check
        registerAndLogin("support-a@clinic.in", "StrongPass!123", "Support A");
        mockMvc.perform(post("/api/v1/tenants/{t}/memberships", tenantA).session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", "support-a@clinic.in", "roleCode", "SUPPORT_AGENT"))))
                .andExpect(status().isCreated());
        MockHttpSession supportA = login("support-a@clinic.in", "StrongPass!123");

        // 2. Connect mock WhatsApp channel and simulate inbound message from customer (opens 24h window!)
        String channelAId = readField(mockMvc.perform(post("/api/v1/tenants/{t}/messaging/channels", tenantA)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "channelKey", "booking-clinic-a",
                                "provider", "MOCK_WHATSAPP",
                                "displayName", "Clinic Desk",
                                "phoneNumberId", "555001122",
                                "autoCreateLead", true
                        ))))
                .andExpect(status().isCreated()).andReturn(), "id");

        String convId = readField(mockMvc.perform(post("/api/v1/tenants/{t}/messaging/channels/{c}/simulate-inbound", tenantA, channelAId)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "fromPhone", "+919876543299",
                                "senderName", "Priya Nair",
                                "textBody", "Hi, I would like to book a consultation."
                        ))))
                .andExpect(status().isCreated()).andReturn(), "conversationId");

        String customerA = readField(mockMvc.perform(get("/api/v1/tenants/{t}/messaging/conversations/{c}", tenantA, convId)
                        .session(ownerA))
                .andExpect(status().isOk()).andReturn(), "customerId");

        // Create Tenant B customer for cross-tenant test
        String customerB = readField(mockMvc.perform(post("/api/v1/tenants/{t}/crm/customers", tenantB)
                        .session(ownerB).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("firstName", "Foreign", "phone", "+919111111111"))))
                .andExpect(status().isCreated()).andReturn(), "id");

        // 3. RBAC check: SUPPORT_AGENT cannot create categories or services
        mockMvc.perform(post("/api/v1/tenants/{t}/service-categories", tenantA).session(supportA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", "Unauthorized Cat"))))
                .andExpect(status().isForbidden());

        // 4. Create category, service, branch override price, and resource
        String catId = readField(mockMvc.perform(post("/api/v1/tenants/{t}/service-categories", tenantA)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", "Dental Care", "description", "Routine care"))))
                .andExpect(status().isCreated()).andReturn(), "id");

        String serviceId = readField(mockMvc.perform(post("/api/v1/tenants/{t}/services", tenantA)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "categoryId", catId,
                                "name", "Dental Consultation",
                                "durationMinutes", 30,
                                "bufferMinutes", 0,
                                "priceMinorUnits", 80000,
                                "currency", "INR",
                                "branchIds", List.of(branchA)
                        ))))
                .andExpect(status().isCreated()).andReturn(), "id");

        mockMvc.perform(put("/api/v1/tenants/{t}/services/{s}/branches/{b}", tenantA, serviceId, branchA)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("available", true, "overridePriceMinorUnits", 75000))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.branches[0].overridePriceMinorUnits").value(75000));

        // Create resource on Tenant A and another on Tenant B
        String resourceA = readField(mockMvc.perform(post("/api/v1/tenants/{t}/resources", tenantA)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "branchId", branchA,
                                "name", "Dr. Kavya Rao",
                                "roleTitle", "Dentist",
                                "serviceIds", List.of(serviceId)
                        ))))
                .andExpect(status().isCreated()).andReturn(), "id");

        String resourceB = readField(mockMvc.perform(post("/api/v1/tenants/{t}/resources", tenantB)
                        .session(ownerB).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "branchId", branchB,
                                "name", "Stylist B"
                        ))))
                .andExpect(status().isCreated()).andReturn(), "id");

        // 5. Configure branch hours & resource availability for target date (next Tuesday)
        LocalDate targetDate = LocalDate.of(2026, 12, 29); // Tuesday (dow=2)
        int dow = targetDate.getDayOfWeek().getValue();

        mockMvc.perform(put("/api/v1/tenants/{t}/branches/{b}/hours", tenantA, branchA)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(List.of(Map.of(
                                "dayOfWeek", dow, "openTime", "09:00:00", "closeTime", "13:00:00", "closed", false
                        )))))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/tenants/{t}/resources/{r}/availability", tenantA, resourceA)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(List.of(Map.of(
                                "dayOfWeek", dow, "startTime", "10:00:00", "endTime", "12:00:00", "slotIntervalMinutes", 30
                        )))))
                .andExpect(status().isOk());

        // Block 11:30-12:00 with time-off
        ZoneId ist = ZoneId.of("Asia/Kolkata");
        Instant offStart = targetDate.atTime(LocalTime.of(11, 30)).atZone(ist).toInstant();
        Instant offEnd = targetDate.atTime(LocalTime.of(12, 0)).atZone(ist).toInstant();
        mockMvc.perform(post("/api/v1/tenants/{t}/resources/{r}/time-off", tenantA, resourceA)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "startAt", offStart.toString(), "endAt", offEnd.toString(), "reason", "Staff meeting"
                        ))))
                .andExpect(status().isCreated());

        // 6. Query available slots -> expects 10:00, 10:30, 11:00 (11:30 blocked by time-off)
        MvcResult slotsRes = mockMvc.perform(get("/api/v1/tenants/{t}/availability", tenantA)
                        .session(ownerA)
                        .param("branchId", branchA)
                        .param("serviceId", serviceId)
                        .param("date", targetDate.toString()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode slots = json.readTree(slotsRes.getResponse().getContentAsString());
        assertThat(slots.size()).isEqualTo(3);
        Instant slot1000 = Instant.parse(slots.get(0).path("startAt").asString());
        Instant slot1030 = Instant.parse(slots.get(1).path("startAt").asString());
        Instant slot1100 = Instant.parse(slots.get(2).path("startAt").asString());

        // 7. Cross-tenant customer and resource references MUST be rejected
        mockMvc.perform(post("/api/v1/tenants/{t}/bookings", tenantA)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "branchId", branchA, "customerId", customerB,
                                "serviceId", serviceId, "resourceId", resourceA, "startAt", slot1000.toString()
                        ))))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/tenants/{t}/bookings", tenantA)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "branchId", branchA, "customerId", customerA,
                                "serviceId", serviceId, "resourceId", resourceB, "startAt", slot1000.toString()
                        ))))
                .andExpect(status().isNotFound());

        // 8. CONCURRENCY TEST: Two parallel threads race to book the exact same slot (10:00)
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        String payload1000 = json.writeValueAsString(Map.of(
                "branchId", branchA, "customerId", customerA,
                "serviceId", serviceId, "resourceId", resourceA, "startAt", slot1000.toString()
        ));

        Future<MvcResult> f1 = pool.submit(() -> {
            ready.countDown();
            go.await(5, TimeUnit.SECONDS);
            return mockMvc.perform(post("/api/v1/tenants/{t}/bookings", tenantA)
                            .session(ownerA).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload1000))
                    .andReturn();
        });
        Future<MvcResult> f2 = pool.submit(() -> {
            ready.countDown();
            go.await(5, TimeUnit.SECONDS);
            return mockMvc.perform(post("/api/v1/tenants/{t}/bookings", tenantA)
                            .session(ownerA).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload1000))
                    .andReturn();
        });

        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        go.countDown();
        int s1 = f1.get(10, TimeUnit.SECONDS).getResponse().getStatus();
        int s2 = f2.get(10, TimeUnit.SECONDS).getResponse().getStatus();
        pool.shutdownNow();

        assertThat(List.of(s1, s2)).containsExactlyInAnyOrder(201, 409);

        MvcResult winnerResult = s1 == 201 ? f1.get() : f2.get();
        String bookingId = readField(winnerResult, "id");
        assertThat(json.readTree(winnerResult.getResponse().getContentAsString()).path("priceMinorUnits").asLong()).isEqualTo(75000L);

        // Verify exactly 1 active booking exists for that resource
        Integer activeCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM bookings WHERE tenant_id = ? AND status IN ('PENDING', 'CONFIRMED')",
                Integer.class, UUID.fromString(tenantA)
        );
        assertThat(activeCount).isEqualTo(1);

        // 9. Sequential overlapping booking rejected (409)
        mockMvc.perform(post("/api/v1/tenants/{t}/bookings", tenantA)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload1000))
                .andExpect(status().isConflict());

        // 10. Idempotent booking creation on 10:30 slot (repeat returns identical ID, zero extra notifications)
        String payload1030 = json.writeValueAsString(Map.of(
                "branchId", branchA, "customerId", customerA,
                "serviceId", serviceId, "resourceId", resourceA, "startAt", slot1030.toString()
        ));
        String idemBooking1 = readField(mockMvc.perform(post("/api/v1/tenants/{t}/bookings", tenantA)
                        .session(ownerA).with(csrf())
                        .header("Idempotency-Key", "idem-1030-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload1030))
                .andExpect(status().isCreated()).andReturn(), "id");
        String idemBooking2 = readField(mockMvc.perform(post("/api/v1/tenants/{t}/bookings", tenantA)
                        .session(ownerA).with(csrf())
                        .header("Idempotency-Key", "idem-1030-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload1030))
                .andExpect(status().isCreated()).andReturn(), "id");
        assertThat(idemBooking1).isEqualTo(idemBooking2);

        // 11. Confirm booking, reschedule booking, check invalid terminal transition, then cancel
        mockMvc.perform(patch("/api/v1/tenants/{t}/bookings/{b}/status", tenantA, bookingId)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("status", "CONFIRMED", "reason", "Phone confirmed"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        mockMvc.perform(post("/api/v1/tenants/{t}/bookings/{b}/reschedule", tenantA, bookingId)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("newStartAt", slot1100.toString(), "reason", "Customer requested 11:00"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.startAt").value(slot1100.toString()));

        mockMvc.perform(get("/api/v1/tenants/{t}/bookings/{b}/reschedules", tenantA, bookingId)
                        .session(ownerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        // Cancel second booking and ensure terminal transitions are blocked
        mockMvc.perform(post("/api/v1/tenants/{t}/bookings/{b}/cancel", tenantA, idemBooking1)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("reason", "Change of plan"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(patch("/api/v1/tenants/{t}/bookings/{b}/status", tenantA, idemBooking1)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("status", "CONFIRMED"))))
                .andExpect(status().isConflict());

        // 12. List bookings without optional date filters (PG17 null-param regression guard) + summary & cross-tenant isolation
        mockMvc.perform(get("/api/v1/tenants/{t}/bookings", tenantA).session(ownerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(2));

        mockMvc.perform(get("/api/v1/tenants/{t}/bookings/summary", tenantA).session(ownerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalBookings").value(2))
                .andExpect(jsonPath("$.confirmedBookings").value(1))
                .andExpect(jsonPath("$.cancelledBookings").value(1))
                .andExpect(jsonPath("$.confirmedRevenueByCurrency[0].amountMinorUnits").value(75000));

        mockMvc.perform(get("/api/v1/tenants/{t}/bookings/{b}", tenantA, bookingId).session(ownerB))
                .andExpect(status().isForbidden());

        // 13. Verify booking WhatsApp mock notifications were sent without duplicates!
        Integer notifCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM messages WHERE tenant_id = ? AND idempotency_key LIKE 'booking:%'",
                Integer.class, UUID.fromString(tenantA)
        );
        // Expected: created(b1), created(b2), confirmed(b1), rescheduled(b1:1), cancelled(b2) = 5 exact notifications!
        assertThat(notifCount).isEqualTo(5);

        // 14. Verify audit records persisted
        Integer auditCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_logs WHERE tenant_id = ? AND action IN ('SERVICE_CREATED', 'BOOKING_CREATED', 'BOOKING_STATUS_CHANGED', 'BOOKING_RESCHEDULED')",
                Integer.class, UUID.fromString(tenantA)
        );
        assertThat(auditCount).isGreaterThanOrEqualTo(6);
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
                                "name", name, "businessCategory", "Healthcare",
                                "defaultTimezone", "Asia/Kolkata", "defaultCurrency", "INR"
                        ))))
                .andExpect(status().isCreated()).andReturn(), "id");
    }

    private String fetchFirstBranchId(MockHttpSession session, String tenantId) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/v1/tenants/{t}/branches", tenantId).session(session))
                .andExpect(status().isOk()).andReturn();
        return json.readTree(res.getResponse().getContentAsString()).get(0).path("id").asString();
    }

    private String readField(MvcResult result, String field) throws Exception {
        return json.readTree(result.getResponse().getContentAsString()).path(field).asString();
    }
}
