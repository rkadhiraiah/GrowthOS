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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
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
class Sprint3AuthTenantIntegrationTest {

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
    void enforcesCsrfProtectionAndCookieIssuance() throws Exception {
        // Without CSRF token -> 403 Forbidden
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nocsrf@example.com\",\"password\":\"StrongPass!123\",\"fullName\":\"No Csrf\"}"))
                .andExpect(status().isForbidden());

        // GET /csrf issues XSRF-TOKEN cookie and returns token payload
        mockMvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(cookie().exists("XSRF-TOKEN"))
                .andExpect(jsonPath("$.headerName").value("X-XSRF-TOKEN"))
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void fullAuthOnboardingRbacAndCrossTenantIsolationFlow() throws Exception {
        // 1. Unauthenticated protected requests rejected (401)
        mockMvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/tenants")).andExpect(status().isUnauthorized());

        // 2. Register Owner A, Owner B, Admin C, Agent D, Sales E
        registerUser("ownera@clinic.in", "StrongOwnerA!123", "Owner A");
        registerUser("ownerb@salon.in", "StrongOwnerB!123", "Owner B");
        registerUser("adminc@clinic.in", "StrongAdminC!123", "Admin C");
        registerUser("agentd@clinic.in", "StrongAgentD!123", "Agent D");
        registerUser("salese@clinic.in", "StrongSalesE!123", "Sales E");

        // Duplicate email rejected (409)
        mockMvc.perform(post("/api/v1/auth/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"OWNERA@clinic.in\",\"password\":\"StrongOwnerA!123\",\"fullName\":\"Dup\"}"))
                .andExpect(status().isConflict());

        // Password stored hashed (BCrypt), never plaintext
        String storedHash = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM users WHERE email = 'ownera@clinic.in'", String.class
        );
        assertThat(storedHash).startsWith("$2").doesNotContain("StrongOwnerA!123");

        // 3. Invalid login rejected (401) and audited
        mockMvc.perform(post("/api/v1/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ownera@clinic.in\",\"password\":\"WrongPassword!\"}"))
                .andExpect(status().isUnauthorized());

        Integer failedAudits = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_logs WHERE action = 'USER_LOGIN_FAILED'", Integer.class
        );
        assertThat(failedAudits).isGreaterThanOrEqualTo(1);

        // 4. Login Owner A -> session cookie, session fixation rotation, /me works
        MockHttpSession initialSession = new MockHttpSession();
        String initialSessionId = initialSession.getId();
        MvcResult loginAResult = mockMvc.perform(post("/api/v1/auth/login").with(csrf())
                        .session(initialSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ownera@clinic.in\",\"password\":\"StrongOwnerA!123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ownera@clinic.in"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn();
        MockHttpSession sessionA = (MockHttpSession) loginAResult.getRequest().getSession(false);
        assertThat(sessionA).isNotNull();
        assertThat(sessionA.getId()).isNotEqualTo(initialSessionId);

        mockMvc.perform(get("/api/v1/auth/me").session(sessionA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Owner A"));

        // 5. Owner A creates Business A + completes onboarding + creates branch
        MvcResult tenantARes = mockMvc.perform(post("/api/v1/tenants").with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Smile Dental Clinic\",\"businessCategory\":\"Dental Clinic\",\"defaultBranchName\":\"Indiranagar\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("BUSINESS_OWNER"))
                .andExpect(jsonPath("$.branchCount").value(1))
                .andReturn();
        String tenantAId = readJson(tenantARes).get("id").asString();

        mockMvc.perform(patch("/api/v1/tenants/" + tenantAId + "/onboarding").with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Smile Dental Clinic\",\"defaultTimezone\":\"Asia/Kolkata\",\"defaultCurrency\":\"INR\",\"businessCategory\":\"Dental Clinic\",\"onboardingCompleted\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.onboardingCompleted").value(true));

        mockMvc.perform(post("/api/v1/tenants/" + tenantAId + "/branches").with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Koramangala\",\"code\":\"KOR\",\"timezone\":\"Asia/Kolkata\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("KOR"));

        // 6. Owner A adds Admin C and Agent D
        MvcResult ownerMembersRes = mockMvc.perform(get("/api/v1/tenants/" + tenantAId + "/memberships").session(sessionA))
                .andExpect(status().isOk())
                .andReturn();
        String ownerAMembershipId = readJson(ownerMembersRes).get(0).get("id").asString();

        mockMvc.perform(post("/api/v1/tenants/" + tenantAId + "/memberships").with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"adminc@clinic.in\",\"roleCode\":\"BUSINESS_ADMIN\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.roleCode").value("BUSINESS_ADMIN"));

        mockMvc.perform(post("/api/v1/tenants/" + tenantAId + "/memberships").with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"agentd@clinic.in\",\"roleCode\":\"SUPPORT_AGENT\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.roleCode").value("SUPPORT_AGENT"));

        // Cannot revoke or demote last active BUSINESS_OWNER (409)
        mockMvc.perform(patch("/api/v1/tenants/" + tenantAId + "/memberships/" + ownerAMembershipId).with(csrf()).session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleCode\":\"SUPPORT_AGENT\"}"))
                .andExpect(status().isConflict());

        // 7. Cross-tenant isolation: Owner B cannot read or mutate Tenant A
        MockHttpSession sessionB = login("ownerb@salon.in", "StrongOwnerB!123");
        mockMvc.perform(post("/api/v1/tenants").with(csrf()).session(sessionB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Glow Salon\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/tenants/" + tenantAId).session(sessionB)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/tenants/" + tenantAId + "/branches").session(sessionB)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/tenants/" + tenantAId + "/memberships").session(sessionB)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/tenants/" + tenantAId + "/audit-logs").session(sessionB)).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/tenants/" + tenantAId + "/branches").with(csrf()).session(sessionB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hack Branch\",\"code\":\"HACK\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/tenants/switch").with(csrf()).session(sessionB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"" + tenantAId + "\"}"))
                .andExpect(status().isForbidden());

        Integer crossTenantAudits = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_logs WHERE tenant_id = ?::uuid AND action = 'CROSS_TENANT_ACCESS_DENIED'",
                Integer.class, tenantAId
        );
        assertThat(crossTenantAudits).isGreaterThanOrEqualTo(5);

        // 8. Privilege escalation prevention: Admin C cannot assign or modify BUSINESS_OWNER
        MockHttpSession sessionC = login("adminc@clinic.in", "StrongAdminC!123");
        mockMvc.perform(post("/api/v1/tenants/" + tenantAId + "/memberships").with(csrf()).session(sessionC)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"salese@clinic.in\",\"roleCode\":\"BUSINESS_OWNER\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/tenants/" + tenantAId + "/memberships/" + ownerAMembershipId).with(csrf()).session(sessionC)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"REVOKED\"}"))
                .andExpect(status().isForbidden());

        // Admin C CAN assign non-admin role (SALES_AGENT)
        mockMvc.perform(post("/api/v1/tenants/" + tenantAId + "/memberships").with(csrf()).session(sessionC)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"salese@clinic.in\",\"roleCode\":\"SALES_AGENT\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.roleCode").value("SALES_AGENT"));

        // 9. Support Agent D cannot manage branches, memberships, or view audit logs
        MockHttpSession sessionD = login("agentd@clinic.in", "StrongAgentD!123");
        mockMvc.perform(get("/api/v1/tenants/" + tenantAId).session(sessionD)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/tenants/" + tenantAId + "/branches").session(sessionD)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/tenants/" + tenantAId + "/memberships").session(sessionD)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/tenants/" + tenantAId + "/audit-logs").session(sessionD)).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/tenants/" + tenantAId + "/branches").with(csrf()).session(sessionD)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Blocked\",\"code\":\"BLK\"}"))
                .andExpect(status().isForbidden());

        // 10. Audit log records visible to Owner A include privilege escalation denials
        mockMvc.perform(get("/api/v1/tenants/" + tenantAId + "/audit-logs?limit=50").session(sessionA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.action == 'PRIVILEGE_ESCALATION_DENIED')]").exists())
                .andExpect(jsonPath("$[?(@.action == 'TENANT_CREATED')]").exists());

        // 11. Logout invalidates session
        mockMvc.perform(post("/api/v1/auth/logout").with(csrf()).session(sessionA))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/auth/me").session(sessionA))
                .andExpect(status().isUnauthorized());
    }

    private void registerUser(String email, String password, String fullName) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\",\"fullName\":\"" + fullName + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    private MockHttpSession login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
