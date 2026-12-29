package com.growthos.integration;

import com.growthos.analytics.api.AnalyticsAgentPort;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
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

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
        "growthos.ads.live-enabled=false",
        "server.servlet.session.cookie.secure=false"
})
class Sprint10AnalyticsDashboardIntegrationTest {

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
    private AnalyticsAgentPort analyticsAgentPort;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void unifiedAnalyticsTemplatesCustomDashboardsOptimisticLockingRbacExportsAndIsolation() throws Exception {
        // 1. Setup Tenant A (Owner + Support Agent) and Tenant B (Owner)
        MockHttpSession ownerA = registerAndLogin("an-owner-a@biz.in", "StrongPass!123", "Analytics Owner A");
        String tenantA = createTenant(ownerA, "Apex Analytics Salon");
        MockHttpSession ownerB = registerAndLogin("an-owner-b@biz.in", "StrongPass!123", "Analytics Owner B");
        String tenantB = createTenant(ownerB, "Other Salon B");

        registerAndLogin("an-support-a@biz.in", "StrongPass!123", "Support A");
        mockMvc.perform(post("/api/v1/tenants/{t}/memberships", tenantA).session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", "an-support-a@biz.in", "roleCode", "SUPPORT_AGENT"))))
                .andExpect(status().isCreated());
        MockHttpSession supportA = login("an-support-a@biz.in", "StrongPass!123");

        // 2. Empty dataset returns valid zeroed overview + business timezone metadata
        mockMvc.perform(get("/api/v1/tenants/{t}/analytics/overview", tenantA).session(ownerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.metadata.businessTimezone").value("Asia/Kolkata"))
                .andExpect(jsonPath("$.crm.totalCustomers").value(0))
                .andExpect(jsonPath("$.bookings.totalBookings").value(0))
                .andExpect(jsonPath("$.messaging.totalConversations").value(0))
                .andExpect(jsonPath("$.broadcasts.totalCampaigns").value(0))
                .andExpect(jsonPath("$.agents.totalExecutions").value(0));

        // Invalid date ranges rejected
        mockMvc.perform(get("/api/v1/tenants/{t}/analytics/overview", tenantA).session(ownerA)
                        .param("fromDate", "2026-12-30").param("toDate", "2026-12-01"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/tenants/{t}/analytics/overview", tenantA).session(ownerA)
                        .param("fromDate", "2025-01-01").param("toDate", "2026-12-30"))
                .andExpect(status().isBadRequest());

        // 3. Seed real CRM customer + lead and verify live aggregation across endpoints
        String custId = readField(mockMvc.perform(post("/api/v1/tenants/{t}/crm/customers", tenantA)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("firstName", "Kavya", "phone", "+919833333301"))))
                .andExpect(status().isCreated()).andReturn(), "id");
        mockMvc.perform(post("/api/v1/tenants/{t}/crm/leads", tenantA).session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "customerId", custId, "title", "Bridal Makeup Inquiry", "source", "WHATSAPP"
                        ))))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/tenants/{t}/analytics/crm", tenantA).session(ownerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.metrics.totalCustomers").value(1))
                .andExpect(jsonPath("$.metrics.totalLeads").value(1));
        mockMvc.perform(get("/api/v1/tenants/{t}/analytics/messaging", tenantA).session(ownerA)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/tenants/{t}/analytics/bookings", tenantA).session(ownerA)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/tenants/{t}/analytics/broadcasts", tenantA).session(ownerA)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/tenants/{t}/analytics/ads", tenantA).session(ownerA)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/tenants/{t}/analytics/agents", tenantA).session(ownerA)).andExpect(status().isOk());

        // 4. Verify 4 seeded predefined templates + widget catalog
        mockMvc.perform(get("/api/v1/tenants/{t}/dashboards/templates", tenantA).session(ownerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4));
        mockMvc.perform(get("/api/v1/tenants/{t}/dashboards/widgets/catalog", tenantA).session(ownerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(8));

        // Support agent CANNOT create TENANT_SHARED dashboard (403)
        mockMvc.perform(post("/api/v1/tenants/{t}/dashboards", tenantA).session(supportA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "name", "Unauthorized Shared", "visibility", "TENANT_SHARED"
                        ))))
                .andExpect(status().isForbidden());

        // Owner creates default dashboard from SERVICE_BUSINESS template (5 seeded widgets)
        MvcResult dashRes = mockMvc.perform(post("/api/v1/tenants/{t}/dashboards", tenantA)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "name", "Owner Home Dashboard",
                                "templateKey", "SERVICE_BUSINESS",
                                "visibility", "TENANT_SHARED",
                                "isDefault", true
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isDefault").value(true))
                .andExpect(jsonPath("$.widgets.length()").value(5))
                .andReturn();
        String dashId = readField(dashRes, "id");
        long initialVersion = json.readTree(dashRes.getResponse().getContentAsString()).get("version").asLong();

        // Cross-tenant isolation: Owner B cannot view Tenant A dashboard or analytics
        mockMvc.perform(get("/api/v1/tenants/{t}/dashboards/{d}", tenantA, dashId).session(ownerB))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/tenants/{t}/dashboards/{d}", tenantB, dashId).session(ownerB))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/tenants/{t}/analytics/overview", tenantA).session(ownerB))
                .andExpect(status().isForbidden());

        // Optimistic locking check: stale version rejected with 409
        mockMvc.perform(patch("/api/v1/tenants/{t}/dashboards/{d}", tenantA, dashId)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", "Updated Home", "version", initialVersion))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Updated Home"));
        mockMvc.perform(patch("/api/v1/tenants/{t}/dashboards/{d}", tenantA, dashId)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", "Stale Write", "version", initialVersion))))
                .andExpect(status().isConflict());

        // 5. Widget validation: block unsafe config key, allow valid add/reorder/resize/delete
        mockMvc.perform(post("/api/v1/tenants/{t}/dashboards/{d}/widgets", tenantA, dashId)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "widgetType", "KPI_CARD",
                                "title", "Evil Widget",
                                "metricKey", "crm.customers",
                                "configJson", Map.of("sql", "DROP TABLE users")
                        ))))
                .andExpect(status().isBadRequest());

        String widgetId = readField(mockMvc.perform(post("/api/v1/tenants/{t}/dashboards/{d}/widgets", tenantA, dashId)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "widgetType", "DATA_TABLE",
                                "title", "Ads ROAS Table",
                                "metricKey", "ads.roas",
                                "colSpan", 6,
                                "rowSpan", 1,
                                "configJson", Map.of("subtitle", "By currency")
                        ))))
                .andExpect(status().isCreated()).andReturn(), "id");

        mockMvc.perform(patch("/api/v1/tenants/{t}/dashboards/{d}/widgets/{w}", tenantA, dashId, widgetId)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("positionOrder", 0, "colSpan", 12, "visible", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.colSpan").value(12))
                .andExpect(jsonPath("$.positionOrder").value(0));

        mockMvc.perform(delete("/api/v1/tenants/{t}/dashboards/{d}/widgets/{w}", tenantA, dashId, widgetId)
                        .session(ownerA).with(csrf()))
                .andExpect(status().isNoContent());

        // 6. CSV Report Export (manager only, zero PII, cross-tenant blocked)
        mockMvc.perform(post("/api/v1/tenants/{t}/reports/exports", tenantA).session(supportA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("domain", "OVERVIEW"))))
                .andExpect(status().isForbidden());

        MvcResult exportRes = mockMvc.perform(post("/api/v1/tenants/{t}/reports/exports", tenantA)
                        .session(ownerA).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("domain", "CRM"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.format").value("CSV"))
                .andReturn();
        String csv = json.readTree(exportRes.getResponse().getContentAsString()).get("contentCsv").asString();
        assertThat(csv).contains("CRM,total_customers,1,").doesNotContain("Kavya").doesNotContain("+919833333301");
        String exportId = readField(exportRes, "id");
        mockMvc.perform(get("/api/v1/tenants/{t}/reports/exports/{e}", tenantA, exportId).session(ownerB))
                .andExpect(status().isForbidden());

        // 7. AnalyticsAgentPort returns strictly read-only metrics
        UUID tUuid = UUID.fromString(tenantA);
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        assertThat(analyticsAgentPort.getLeadConversionMetrics(tUuid, today.minusDays(7), today).totalCustomers()).isEqualTo(1L);
        assertThat(analyticsAgentPort.getBookingPerformance(tUuid, today.minusDays(7), today).totalBookings()).isZero();
        assertThat(analyticsAgentPort.getWhatsAppEngagement(tUuid, today.minusDays(7), today).totalConversations()).isZero();
        assertThat(analyticsAgentPort.getBroadcastPerformance(tUuid, today.minusDays(7), today).totalCampaigns()).isZero();
        assertThat(analyticsAgentPort.getAdvertisingROAS(tUuid, today.minusDays(7), today).byCurrency()).isEmpty();
        assertThat(analyticsAgentPort.getAgentExecutionSummary(tUuid, today.minusDays(7), today).totalExecutions()).isZero();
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
                                "name", name, "businessCategory", "Salon",
                                "defaultTimezone", "Asia/Kolkata", "defaultCurrency", "INR"
                        ))))
                .andExpect(status().isCreated()).andReturn(), "id");
    }

    private String readField(MvcResult result, String field) throws Exception {
        return json.readTree(result.getResponse().getContentAsString()).get(field).asString();
    }
}
