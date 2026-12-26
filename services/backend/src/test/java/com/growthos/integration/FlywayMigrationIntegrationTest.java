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
    void appliesV1MigrationAndCreatesExpectedTablesAndConstraints() {
        Integer appliedCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '1' AND success = TRUE",
                Integer.class
        );
        assertThat(appliedCount).isEqualTo(1);

        List<String> tables = jdbcTemplate.queryForList(
                "SELECT tablename FROM pg_tables WHERE schemaname = 'public' ORDER BY tablename",
                String.class
        );
        assertThat(tables).contains("tenants", "branches", "users", "memberships", "audit_logs", "flyway_schema_history");

        Integer auditIdx = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pg_indexes WHERE schemaname = 'public' AND indexname = 'idx_audit_logs_tenant_created'",
                Integer.class
        );
        assertThat(auditIdx).isEqualTo(1);

        Integer uniqueConstraints = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.table_constraints " +
                        "WHERE table_schema = 'public' AND constraint_name IN " +
                        "('uq_branches_tenant_id', 'uq_branches_tenant_code', 'uq_memberships_tenant_user')",
                Integer.class
        );
        assertThat(uniqueConstraints).isEqualTo(3);
    }

    @Test
    void rejectsBranchReferencingNonExistentTenant() {
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO branches (id, tenant_id, name, code) VALUES " +
                        "('00000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-000000000099', 'Ghost', 'GH')"
        )).hasMessageContaining("foreign key constraint");
    }
}
