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
    void appliesV1ToV9MigrationsAndCreatesExpectedTablesAndConstraints() {
        Integer appliedCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE version IN ('1', '2', '3', '4', '5', '6', '7', '8', '9') AND success = TRUE",
                Integer.class
        );
        assertThat(appliedCount).isEqualTo(9);

        List<String> tables = jdbcTemplate.queryForList(
                "SELECT tablename FROM pg_tables WHERE schemaname = 'public' ORDER BY tablename",
                String.class
        );
        assertThat(tables).contains(
                "tenants", "branches", "users", "memberships", "audit_logs", "flyway_schema_history",
                "customers", "leads", "customer_notes", "lead_activities", "lead_assignment_history",
                "channel_connections", "conversations", "messages", "message_delivery_events",
                "webhook_events", "customer_consents", "message_templates", "messaging_usage",
                "service_categories", "services", "service_branch_availability", "branch_operating_hours",
                "staff_resources", "resource_services", "resource_availability", "resource_time_off",
                "bookings", "booking_status_history", "booking_reschedule_history",
                "agent_definitions", "agent_executions", "agent_tool_calls", "agent_approvals",
                "agent_memory", "agent_usage", "agent_evaluations",
                "audience_segments", "broadcast_campaigns", "broadcast_recipients", "broadcast_approvals",
                "dispatch_jobs", "dispatch_attempts", "dead_letter_jobs",
                "workflow_definitions", "workflow_executions", "workflow_steps",
                "ad_connections", "ad_accounts", "ad_campaigns", "ad_sets", "ad_creatives",
                "ad_insights", "ad_approvals", "ad_sync_jobs", "lead_attributions", "conversion_events",
                "social_post_drafts",
                "dashboard_templates", "dashboards", "dashboard_widgets",
                "dashboard_preferences", "analytics_snapshots", "report_exports"
        );

        Integer v3v4v5Constraints = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.table_constraints " +
                        "WHERE table_schema = 'public' AND constraint_name IN " +
                        "('uq_customers_tenant_id', 'uq_leads_tenant_id', 'fk_leads_tenant_customer', " +
                        "'fk_conversations_channel', 'fk_conversations_customer', 'fk_messages_conversation', " +
                        "'fk_customer_consents_customer', 'fk_webhook_events_channel', " +
                        "'fk_bookings_customer', 'fk_bookings_service', 'fk_bookings_resource_branch')",
                Integer.class
        );
        assertThat(v3v4v5Constraints).isEqualTo(11);

        Integer gistExclusion = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pg_constraint WHERE conname = 'ex_bookings_no_overlap' AND contype = 'x'",
                Integer.class
        );
        assertThat(gistExclusion).isEqualTo(1);
    }

    @Test
    void rejectsBranchReferencingNonExistentTenant() {
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO branches (id, tenant_id, name, code) VALUES " +
                        "('00000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-000000000099', 'Ghost', 'GH')"
        )).hasMessageContaining("foreign key constraint");
    }
}
