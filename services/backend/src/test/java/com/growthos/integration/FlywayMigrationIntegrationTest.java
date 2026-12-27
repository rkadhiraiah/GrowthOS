package com.growthos.integration;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.util.List;
import java.util.TimeZone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "growthos.dev-auth-enabled=false"
})
class FlywayMigrationIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:pg17").asCompatibleSubstituteFor("postgres")
    );

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeAll
    static void setUtcTimezone() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    }

    @Test
    void appliesV1ToV3MigrationsAndCreatesExpectedTablesAndConstraints() {
        Integer appliedCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE version IN ('1', '2', '3') AND success = TRUE",
                Integer.class
        );
        assertThat(appliedCount).isEqualTo(3);

        List<String> tables = jdbcTemplate.queryForList(
                "SELECT tablename FROM pg_tables WHERE schemaname = 'public' ORDER BY tablename",
                String.class
        );
        assertThat(tables).contains(
                "tenants", "branches", "users", "memberships", "audit_logs", "flyway_schema_history",
                "customers", "leads", "customer_notes", "lead_activities", "lead_assignment_history"
        );

        Integer v3Constraints = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.table_constraints " +
                        "WHERE table_schema = 'public' AND constraint_name IN " +
                        "('uq_customers_tenant_id', 'uq_leads_tenant_id', 'fk_leads_tenant_customer', " +
                        "'fk_customer_notes_tenant_customer', 'fk_lead_activities_tenant_lead', 'fk_lead_assignments_tenant_lead')",
                Integer.class
        );
        assertThat(v3Constraints).isEqualTo(6);
    }

    @Test
    void rejectsBranchReferencingNonExistentTenant() {
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO branches (id, tenant_id, name, code) VALUES " +
                        "('00000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-000000000099', 'Ghost', 'GH')"
        )).hasMessageContaining("foreign key constraint");
    }
}
