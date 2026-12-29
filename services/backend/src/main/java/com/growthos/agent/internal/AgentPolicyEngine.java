package com.growthos.agent.internal;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

/**
 * Authoritative policy engine deciding ALLOW, REQUIRE_APPROVAL, or DENY for every AI tool call.
 * Models can never elevate their own autonomy or override tenant scope.
 */
@Component
public class AgentPolicyEngine {

    public enum DecisionType {
        ALLOW,
        REQUIRE_APPROVAL,
        DENY
    }

    public record PolicyDecision(DecisionType type, String reason) {}

    private final ToolRegistry toolRegistry;

    public AgentPolicyEngine(ToolRegistry toolRegistry) {
        this.toolRegistry = toolRegistry;
    }

    public PolicyDecision evaluate(
            AgentDefinitionEntity agent,
            AgentExecutionEntity execution,
            String toolName,
            Map<String, Object> proposedArgs,
            boolean hasValidApproval,
            Instant now
    ) {
        if (!agent.isEnabled()) {
            return new PolicyDecision(DecisionType.DENY, "Agent is disabled.");
        }
        ToolRegistry.ToolDescriptor tool = toolRegistry.find(toolName).orElse(null);
        if (tool == null) {
            return new PolicyDecision(DecisionType.DENY, "Tool is not registered.");
        }
        if (agent.getAllowedTools() == null || !agent.getAllowedTools().contains(toolName)) {
            return new PolicyDecision(DecisionType.DENY, "Tool is not in agent allowlist.");
        }
        // Reject any attempt by model output to inject a foreign tenantId.
        if (proposedArgs != null && proposedArgs.containsKey("tenantId")) {
            Object argTenant = proposedArgs.get("tenantId");
            if (argTenant != null && !execution.getTenantId().toString().equals(argTenant.toString())) {
                return new PolicyDecision(DecisionType.DENY, "Cross-tenant argument rejected by policy.");
            }
        }
        if (!hasValidApproval && execution.getToolCallsCount() >= agent.getMaxToolCalls()) {
            return new PolicyDecision(DecisionType.DENY, "Execution tool-call budget exceeded.");
        }
        if (!hasValidApproval && execution.getTotalTokens() >= agent.getMaxTokensPerRun()) {
            return new PolicyDecision(DecisionType.DENY, "Execution token budget exceeded.");
        }
        long elapsedSeconds = Duration.between(execution.getStartedAt(), now).getSeconds();
        if (!hasValidApproval && elapsedSeconds > agent.getMaxDurationSeconds()) {
            return new PolicyDecision(DecisionType.DENY, "Execution duration limit exceeded.");
        }

        if (tool.permissionLevel() == ToolPermissionLevel.READ || tool.permissionLevel() == ToolPermissionLevel.PREPARE) {
            return new PolicyDecision(DecisionType.ALLOW, "Read/prepare tool permitted by allowlist.");
        }

        if (hasValidApproval) {
            return new PolicyDecision(DecisionType.ALLOW, "Approved by authorized human reviewer.");
        }

        // L0/L1 cannot execute writes at all.
        if (agent.getAutonomyLevel() == AutonomyLevel.L0 || agent.getAutonomyLevel() == AutonomyLevel.L1) {
            return new PolicyDecision(DecisionType.DENY, "Agent autonomy level " + agent.getAutonomyLevel() + " forbids mutations.");
        }

        // SENSITIVE_WRITE always requires explicit human approval.
        if (tool.permissionLevel() == ToolPermissionLevel.SENSITIVE_WRITE) {
            return new PolicyDecision(DecisionType.REQUIRE_APPROVAL, "Sensitive mutation requires explicit human approval.");
        }

        // AUTHORIZED_WRITE requires approval unless autonomy >= L3 AND requireApprovalWrites == false.
        if (agent.isRequireApprovalWrites() || agent.getAutonomyLevel() == AutonomyLevel.L2) {
            return new PolicyDecision(DecisionType.REQUIRE_APPROVAL, "Write operation requires human approval at autonomy " + agent.getAutonomyLevel() + ".");
        }

        return new PolicyDecision(DecisionType.ALLOW, "Authorized write permitted by explicit L3/L4 policy.");
    }
}
