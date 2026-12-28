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

import java.util.TimeZone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
        "server.servlet.session.cookie.secure=false"
})
class Sprint4CrmIntegrationTest {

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
    void fullCrmLifecycleAnalyticsTenantIsolationAndRbac() throws Exception {
        // 1. Register users & create two isolated tenants
        registerUser("crm-ownera@clinic.in", "StrongPass!A1", "Owner A");
        registerUser("crm-salesa@clinic.in", "StrongPass!S1", "Sales A");
        registerUser("crm-supporta@clinic.in", "StrongPass!U1", "Support A");
        registerUser("crm-ownerb@salon.in", "StrongPass!B1", "Owner B");

        MockHttpSession sessionA = login("crm-ownera@clinic.in", "StrongPass!A1");
        MockHttpSession sessionSalesA = login("crm-salesa@clinic.in", "StrongPass!S1");
        MockHttpSession sessionSupportA = login("crm-supporta@clinic.in", "StrongPass!U1");
        MockHttpSession sessionB = login("crm-ownerb@salon.in", "StrongPass!B1");

        String tenantA = createTenant(sessionA, "Dental Care A");
        String tenantB = createTenant(sessionB, "Beauty Studio B");

        // Unauthenticated requests return 401
        mockMvc.perform(get("/api/v1/tenants/" + tenantA + "/crm/customers")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/tenants/" + tenantA + "/crm/leads")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/tenants/" + tenantA + "/crm/summary")).andExpect(status().isUnauthorized());

        // Add Sales A and Support A to Tenant A
        String salesAUserId = addMember(sessionA, tenantA, "crm-salesa@clinic.in", "SALES_AGENT");
        addMember(sessionA, tenantA, "crm-supporta@clinic.in", "SUPPORT_AGENT");
        String ownerBUserId = readJson(mockMvc.perform(get("/api/v1/auth/me").session(sessionB)).andReturn()).get("id").asString();

        // 2. Empty dataset summary returns zeros cleanly
        mockMvc.perform(get("/api/v1/tenants/" + tenantA + "/crm/summary").session(sessionA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCustomers").value(0))
                .andExpect(jsonPath("$.activeCustomers").value(0))
                .andExpect(jsonPath("$.totalLeads").value(0))
                .andExpect(jsonPath("$.conversionRatePercent").value(0));

        // 3. Create & validate customers
        mockMvc.perform(post("/api/v1/tenants/" + tenantA + "/crm/customers").with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"\",\"email\":\"invalid-email\"}"))
                .andExpect(status().isBadRequest());

        String customerA1 = readJson(mockMvc.perform(post("/api/v1/tenants/" + tenantA + "/crm/customers").with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Priya\",\"lastName\":\"Nair\",\"email\":\"PRIYA@Example.in\",\"phone\":\"+91 98765-43210\",\"companyName\":\"Nair Designs\",\"source\":\"Instagram\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("priya@example.in"))
                .andExpect(jsonPath("$.phone").value("+919876543210"))
                .andReturn()).get("id").asString();

        // Duplicate active email rejected (409)
        mockMvc.perform(post("/api/v1/tenants/" + tenantA + "/crm/customers").with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Dup\",\"email\":\"priya@example.in\"}"))
                .andExpect(status().isConflict());

        // Customer notes: Support A creates note; Sales A cannot edit Support A's note (403); Support A edits own note; Owner A can archive
        String noteId = readJson(mockMvc.perform(post("/api/v1/tenants/" + tenantA + "/crm/customers/" + customerA1 + "/notes").with(csrf()).session(sessionSupportA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Prefers morning appointments.\"}"))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asString();

        mockMvc.perform(patch("/api/v1/tenants/" + tenantA + "/crm/customers/" + customerA1 + "/notes/" + noteId).with(csrf()).session(sessionSalesA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Unauthorized edit\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/tenants/" + tenantA + "/crm/customers/" + customerA1 + "/notes/" + noteId).with(csrf()).session(sessionSupportA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Prefers Saturday mornings.\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/tenants/" + tenantA + "/crm/customers/" + customerA1 + "/notes/" + noteId + "/archive").with(csrf()).session(sessionA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archivedAt").isNotEmpty());

        mockMvc.perform(get("/api/v1/tenants/" + tenantA + "/crm/customers/" + customerA1 + "/notes").session(sessionA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(0));

        // 4. Create customer in Tenant B; verify cross-tenant customer-to-lead FK is blocked BOTH at API and DB level!
        String customerB1 = readJson(mockMvc.perform(post("/api/v1/tenants/" + tenantB + "/crm/customers").with(csrf()).session(sessionB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Secret\",\"email\":\"secret@salonb.in\"}"))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asString();

        // API rejects foreign-tenant customer link (404)
        mockMvc.perform(post("/api/v1/tenants/" + tenantA + "/crm/leads").with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":\"" + customerB1 + "\",\"title\":\"Spoofed Link\"}"))
                .andExpect(status().isNotFound());

        // DB composite FK constraint blocks raw cross-tenant insert even if app code had a bug!
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO leads (id, tenant_id, customer_id, title, status, currency) " +
                        "VALUES (gen_random_uuid(), ?::uuid, ?::uuid, 'Raw Cross Tenant', 'NEW', 'INR')",
                tenantA, customerB1
        )).hasMessageContaining("fk_leads_tenant_customer");

        // 5. Full E2E sales opportunity flow (NEW -> CONTACTED -> QUALIFIED -> PROPOSAL -> WON)
        String leadWonId = readJson(mockMvc.perform(post("/api/v1/tenants/" + tenantA + "/crm/leads").with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":\"" + customerA1 + "\",\"title\":\"Dental Implant Plan\",\"source\":\"Instagram\",\"estimatedValue\":45000.00,\"currency\":\"INR\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("NEW"))
                .andReturn()).get("id").asString();

        // Reject invalid status jump NEW -> WON (409)
        mockMvc.perform(patch("/api/v1/tenants/" + tenantA + "/crm/leads/" + leadWonId + "/status").with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"WON\"}"))
                .andExpect(status().isConflict());

        // Reject cross-tenant assignment (403)
        mockMvc.perform(patch("/api/v1/tenants/" + tenantA + "/crm/leads/" + leadWonId + "/assign").with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assigneeUserId\":\"" + ownerBUserId + "\"}"))
                .andExpect(status().isForbidden());

        // Reject Sales Agent attempting to reassign (403)
        mockMvc.perform(patch("/api/v1/tenants/" + tenantA + "/crm/leads/" + leadWonId + "/assign").with(csrf()).session(sessionSalesA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assigneeUserId\":\"" + salesAUserId + "\"}"))
                .andExpect(status().isForbidden());

        // Owner A assigns to Sales A, then repeats identically (idempotent — 1 history row!)
        mockMvc.perform(patch("/api/v1/tenants/" + tenantA + "/crm/leads/" + leadWonId + "/assign").with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assigneeUserId\":\"" + salesAUserId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedTo").value(salesAUserId));

        mockMvc.perform(patch("/api/v1/tenants/" + tenantA + "/crm/leads/" + leadWonId + "/assign").with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assigneeUserId\":\"" + salesAUserId + "\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/tenants/" + tenantA + "/crm/leads/" + leadWonId + "/assignments").session(sessionA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1));

        // Progress through pipeline to WON (repeating CONTACTED is idempotent!)
        transitionStatus(sessionA, tenantA, leadWonId, "CONTACTED");
        transitionStatus(sessionA, tenantA, leadWonId, "CONTACTED");
        transitionStatus(sessionA, tenantA, leadWonId, "QUALIFIED");
        transitionStatus(sessionA, tenantA, leadWonId, "PROPOSAL");
        MvcResult wonRes = mockMvc.perform(patch("/api/v1/tenants/" + tenantA + "/crm/leads/" + leadWonId + "/status").with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"WON\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WON"))
                .andExpect(jsonPath("$.closedAt").isNotEmpty())
                .andReturn();
        assertThat(readJson(wonRes).get("closedAt").asString()).isNotBlank();

        // Closed lead cannot be edited (409)
        mockMvc.perform(patch("/api/v1/tenants/" + tenantA + "/crm/leads/" + leadWonId).with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Tampered Closed Lead\"}"))
                .andExpect(status().isConflict());

        // Activity count: LEAD_CREATED(1) + ASSIGNEE_CHANGED(1) + STATUS_CHANGED(4) + LEAD_CLOSED(1) = 7 (no dup CONTACTED!)
        mockMvc.perform(get("/api/v1/tenants/" + tenantA + "/crm/leads/" + leadWonId + "/activities").session(sessionA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(7));

        // Create 1 LOST lead + 2 open leads in separate currencies (INR & USD)
        String leadLostId = readJson(mockMvc.perform(post("/api/v1/tenants/" + tenantA + "/crm/leads").with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Lost Whitening\",\"source\":\"Walk-in\",\"estimatedValue\":8000.00,\"currency\":\"INR\"}"))
                .andExpect(status().isCreated()).andReturn()).get("id").asString();
        transitionStatus(sessionA, tenantA, leadLostId, "LOST");

        mockMvc.perform(post("/api/v1/tenants/" + tenantA + "/crm/leads").with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Open INR\",\"estimatedValue\":20000.00,\"currency\":\"INR\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/tenants/" + tenantA + "/crm/leads").with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Open USD\",\"estimatedValue\":500.00,\"currency\":\"USD\"}"))
                .andExpect(status().isCreated());

        // 6. Archive customer & verify excluded from default list and summary updates
        String customerA2 = readJson(mockMvc.perform(post("/api/v1/tenants/" + tenantA + "/crm/customers").with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Archived\",\"email\":\"arch@example.in\"}"))
                .andExpect(status().isCreated()).andReturn()).get("id").asString();

        mockMvc.perform(post("/api/v1/tenants/" + tenantA + "/crm/customers/" + customerA2 + "/archive").with(csrf()).session(sessionSalesA))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/tenants/" + tenantA + "/crm/customers/" + customerA2 + "/archive").with(csrf()).session(sessionA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ARCHIVED"));

        mockMvc.perform(get("/api/v1/tenants/" + tenantA + "/crm/customers").session(sessionA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1));

        // 7. Verify CRM Analytics Summary (1 WON / (1 WON + 1 LOST) = 50.00%; currencies separated!)
        mockMvc.perform(get("/api/v1/tenants/" + tenantA + "/crm/summary").session(sessionA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCustomers").value(2))
                .andExpect(jsonPath("$.activeCustomers").value(1))
                .andExpect(jsonPath("$.totalLeads").value(4))
                .andExpect(jsonPath("$.wonLeads").value(1))
                .andExpect(jsonPath("$.lostLeads").value(1))
                .andExpect(jsonPath("$.conversionRatePercent").value(50.00))
                .andExpect(jsonPath("$.openPipelineByCurrency[0].currency").value("INR"))
                .andExpect(jsonPath("$.openPipelineByCurrency[0].amount").value(20000.00))
                .andExpect(jsonPath("$.openPipelineByCurrency[1].currency").value("USD"))
                .andExpect(jsonPath("$.openPipelineByCurrency[1].amount").value(500.00));

        // 8. Cross-tenant read/write denials (Tenant B -> Tenant A)
        mockMvc.perform(get("/api/v1/tenants/" + tenantA + "/crm/customers/" + customerA1).session(sessionB)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/tenants/" + tenantA + "/crm/leads/" + leadWonId).session(sessionB)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/tenants/" + tenantA + "/crm/summary").session(sessionB)).andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/tenants/" + tenantA + "/crm/customers/" + customerA1).with(csrf()).session(sessionB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Hack\"}"))
                .andExpect(status().isForbidden());

        // 9. Verify audit trail persisted
        Integer auditCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_logs WHERE tenant_id = ?::uuid AND action IN " +
                        "('CUSTOMER_CREATED','CUSTOMER_ARCHIVED','LEAD_CREATED','LEAD_STATUS_CHANGED','LEAD_ASSIGNED','INVALID_ASSIGNEE_DENIED')",
                Integer.class, tenantA
        );
        assertThat(auditCount).isGreaterThanOrEqualTo(10);
    }

    private void transitionStatus(MockHttpSession session, String tenantId, String leadId, String status) throws Exception {
        mockMvc.perform(patch("/api/v1/tenants/" + tenantId + "/crm/leads/" + leadId + "/status").with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"" + status + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(status));
    }

    private String createTenant(MockHttpSession session, String name) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/tenants").with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(res).get("id").asString();
    }

    private String addMember(MockHttpSession ownerSession, String tenantId, String email, String role) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/tenants/" + tenantId + "/memberships").with(csrf()).session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"roleCode\":\"" + role + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(res).get("userId").asString();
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
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
