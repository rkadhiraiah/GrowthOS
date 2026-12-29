package com.growthos.integration;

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
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.TimeZone;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "growthos.dev-auth-enabled=false",
        "growthos.rate-limit.enabled=true",
        "growthos.rate-limit.auth-per-minute=5",
        "growthos.rate-limit.trusted-proxies=172.28.0.10",
        "server.servlet.session.cookie.secure=false"
})
class Sprint11SecurityHardeningIntegrationTest {

    private static final String TRUSTED_PROXY_IP = "172.28.0.10";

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

    private final ObjectMapper json = new ObjectMapper();

    private static RequestPostProcessor remoteAddr(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }

    @Test
    void enforcesSecurityHeadersHealthProbesRateLimitsAndEightModuleTenantIsolation() throws Exception {
        // 1. Health & actuator probes + security headers
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Correlation-Id"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().exists("Content-Security-Policy"))
                .andExpect(header().exists("Permissions-Policy"));

        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        // 2. Setup Tenant A and Tenant B using distinct direct client peer IPs
        MockHttpSession ownerA = registerAndLogin("sec-a@growthos.local", "StrongPass!123", "Owner A", "198.51.100.1");
        String tenantA = createTenant(ownerA, "Secure Salon A");

        MockHttpSession ownerB = registerAndLogin("sec-b@growthos.local", "StrongPass!123", "Owner B", "198.51.100.2");
        String tenantB = createTenant(ownerB, "Secure Salon B");

        // 3. Tenant B cannot access ANY of the 8 Tenant A modules
        String[] tenantAPaths = {
                "/api/v1/tenants/" + tenantA + "/crm/customers",
                "/api/v1/tenants/" + tenantA + "/messaging/conversations",
                "/api/v1/tenants/" + tenantA + "/bookings",
                "/api/v1/tenants/" + tenantA + "/broadcasts",
                "/api/v1/tenants/" + tenantA + "/ads/campaigns",
                "/api/v1/tenants/" + tenantA + "/agents",
                "/api/v1/tenants/" + tenantA + "/analytics/overview",
                "/api/v1/tenants/" + tenantA + "/workflows",
                "/api/v1/tenants/" + tenantA + "/dashboards",
                "/api/v1/tenants/" + tenantA + "/reports/exports"
        };
        for (String path : tenantAPaths) {
            mockMvc.perform(get(path).session(ownerB).with(remoteAddr("198.51.100.2")))
                    .andExpect(status().isForbidden());
        }

        // Unauthenticated requests return 401
        mockMvc.perform(get("/api/v1/tenants/" + tenantB + "/analytics/overview"))
                .andExpect(status().isUnauthorized());

        // 4. SEC-S11-08: Untrusted direct peer CANNOT spoof or reset auth rate limits via X-Forwarded-For / X-Real-IP / Forwarded
        String attackerIp = "203.0.113.77";
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/auth/login").with(csrf()).with(remoteAddr(attackerIp))
                            .header("X-Forwarded-For", "192.0.2." + (i + 1))
                            .header("X-Real-IP", "192.0.2." + (i + 10))
                            .header("Forwarded", "for=192.0.2." + (i + 20))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of("email", "nobody@growthos.local", "password", "WrongPass!1"))))
                    .andExpect(status().isUnauthorized());
        }
        // 6th attempt with a brand-new forged header MUST still be blocked with 429
        mockMvc.perform(post("/api/v1/auth/login").with(csrf()).with(remoteAddr(attackerIp))
                        .header("X-Forwarded-For", "192.0.2.250")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", "nobody@growthos.local", "password", "WrongPass!1"))))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.status").value(429));

        // 5. SEC-S11-08: Behind the explicitly trusted Nginx proxy, distinct valid clients are NOT grouped together
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/auth/login").with(csrf()).with(remoteAddr(TRUSTED_PROXY_IP))
                            .header("X-Forwarded-For", "198.51.100.50")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of("email", "nobody@growthos.local", "password", "WrongPass!1"))))
                    .andExpect(status().isUnauthorized());
        }
        // Client 198.51.100.50 is throttled...
        mockMvc.perform(post("/api/v1/auth/login").with(csrf()).with(remoteAddr(TRUSTED_PROXY_IP))
                        .header("X-Forwarded-For", "198.51.100.50")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", "nobody@growthos.local", "password", "WrongPass!1"))))
                .andExpect(status().isTooManyRequests());
        // ...while legitimate Client 198.51.100.51 behind the same trusted proxy is NOT blocked!
        mockMvc.perform(post("/api/v1/auth/login").with(csrf()).with(remoteAddr(TRUSTED_PROXY_IP))
                        .header("X-Forwarded-For", "198.51.100.51")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", "nobody@growthos.local", "password", "WrongPass!1"))))
                .andExpect(status().isUnauthorized());
    }

    private MockHttpSession registerAndLogin(String email, String password, String fullName, String peerIp) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register").with(csrf()).with(remoteAddr(peerIp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", password, "fullName", fullName))))
                .andExpect(status().isCreated());
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login").with(csrf()).with(remoteAddr(peerIp))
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
        return json.readTree(res.getResponse().getContentAsString()).get("id").asString();
    }
}
