package com.growthos.agent.internal;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AgentPolicyEngineTest {

    private final ToolRegistry registry = new ToolRegistry();
    private final AgentPolicyEngine policy = new AgentPolicyEngine(registry);

    private AgentDefinitionEntity baseAgent(AutonomyLevel autonomy, boolean enabled, List<String> tools) {
        return new AgentDefinitionEntity(
                UUID.randomUUID(), UUID.randomUUID(), "booking-agent", "Booking Agent", "desc",
                autonomy, "mock", "mock-v1", tools, 5, 3, 2000, 30, true, enabled, Instant.now()
        );
    }

    private AgentExecutionEntity baseExecution(AgentDefinitionEntity agent, Instant now) {
        return new AgentExecutionEntity(
                UUID.randomUUID(), agent.getTenantId(), agent.getId(), UUID.randomUUID(),
                null, null, "corr-1", "book haircut", "mock", now
        );
    }

    @Test
    void enforcesAllowlistDisabledAgentAndCrossTenantArguments() {
        Instant now = Instant.now();
        AgentDefinitionEntity disabled = baseAgent(AutonomyLevel.L2, false, List.of("searchServices"));
        assertThat(policy.evaluate(disabled, baseExecution(disabled, now), "searchServices", Map.of(), false, now).type())
                .isEqualTo(AgentPolicyEngine.DecisionType.DENY);

        AgentDefinitionEntity active = baseAgent(AutonomyLevel.L2, true, List.of("searchServices"));
        AgentExecutionEntity exec = baseExecution(active, now);

        assertThat(policy.evaluate(active, exec, "createBooking", Map.of(), false, now).type())
                .isEqualTo(AgentPolicyEngine.DecisionType.DENY);
        assertThat(policy.evaluate(active, exec, "unknownTool", Map.of(), false, now).type())
                .isEqualTo(AgentPolicyEngine.DecisionType.DENY);
        assertThat(policy.evaluate(active, exec, "searchServices", Map.of("tenantId", UUID.randomUUID().toString()), false, now).type())
                .isEqualTo(AgentPolicyEngine.DecisionType.DENY);
        assertThat(policy.evaluate(active, exec, "searchServices", Map.of("query", "haircut"), false, now).type())
                .isEqualTo(AgentPolicyEngine.DecisionType.ALLOW);
    }

    @Test
    void enforcesApprovalAndBudgetLimits() {
        Instant now = Instant.now();
        AgentDefinitionEntity agent = baseAgent(AutonomyLevel.L2, true, List.of("searchServices", "createBooking", "cancelBooking"));
        AgentExecutionEntity exec = baseExecution(agent, now);

        assertThat(policy.evaluate(agent, exec, "createBooking", Map.of(), false, now).type())
                .isEqualTo(AgentPolicyEngine.DecisionType.REQUIRE_APPROVAL);
        assertThat(policy.evaluate(agent, exec, "createBooking", Map.of(), true, now).type())
                .isEqualTo(AgentPolicyEngine.DecisionType.ALLOW);
        assertThat(policy.evaluate(agent, exec, "cancelBooking", Map.of(), false, now).type())
                .isEqualTo(AgentPolicyEngine.DecisionType.REQUIRE_APPROVAL);

        // L1 forbids mutations altogether
        AgentDefinitionEntity l1 = baseAgent(AutonomyLevel.L1, true, List.of("createBooking"));
        assertThat(policy.evaluate(l1, baseExecution(l1, now), "createBooking", Map.of(), false, now).type())
                .isEqualTo(AgentPolicyEngine.DecisionType.DENY);

        // Exceeded token budget denies further calls
        exec.incrementModelCall(2500, now);
        assertThat(policy.evaluate(agent, exec, "searchServices", Map.of(), false, now).type())
                .isEqualTo(AgentPolicyEngine.DecisionType.DENY);
    }
}
