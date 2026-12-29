package com.growthos.agent.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "agent_tool_calls")
public class AgentToolCallEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "execution_id", nullable = false)
    private UUID executionId;

    @Column(name = "tool_name", nullable = false, length = 80)
    private String toolName;

    @Enumerated(EnumType.STRING)
    @Column(name = "permission_level", nullable = false, length = 32)
    private ToolPermissionLevel permissionLevel;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "arguments_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> argumentsJson;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "arguments_sha256", nullable = false, length = 64)
    private String argumentsSha256;

    @Column(name = "policy_decision", nullable = false, length = 32)
    private String policyDecision;

    @Column(name = "policy_reason", length = 300)
    private String policyReason;

    @Column(name = "execution_status", nullable = false, length = 32)
    private String executionStatus;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "result_summary_json", columnDefinition = "jsonb")
    private Map<String, Object> resultSummaryJson;

    @Column(name = "error_message", length = 400)
    private String errorMessage;

    @Column(name = "latency_ms", nullable = false)
    private long latencyMs;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AgentToolCallEntity() {}

    public AgentToolCallEntity(
            UUID id, UUID tenantId, UUID executionId, String toolName,
            ToolPermissionLevel permissionLevel, Map<String, Object> argumentsJson,
            String argumentsSha256, String policyDecision, String policyReason,
            String executionStatus, Map<String, Object> resultSummaryJson,
            String errorMessage, long latencyMs, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.executionId = executionId;
        this.toolName = toolName;
        this.permissionLevel = permissionLevel;
        this.argumentsJson = argumentsJson == null ? Map.of() : argumentsJson;
        this.argumentsSha256 = argumentsSha256;
        this.policyDecision = policyDecision;
        this.policyReason = policyReason;
        this.executionStatus = executionStatus;
        this.resultSummaryJson = resultSummaryJson;
        this.errorMessage = errorMessage;
        this.latencyMs = latencyMs;
        this.createdAt = now;
    }

    public void markOutcome(String status, Map<String, Object> resultSummary, String error, long latencyMs) {
        this.executionStatus = status;
        this.resultSummaryJson = resultSummary;
        this.errorMessage = error;
        this.latencyMs = latencyMs;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getExecutionId() { return executionId; }
    public String getToolName() { return toolName; }
    public ToolPermissionLevel getPermissionLevel() { return permissionLevel; }
    public Map<String, Object> getArgumentsJson() { return argumentsJson; }
    public String getArgumentsSha256() { return argumentsSha256; }
    public String getPolicyDecision() { return policyDecision; }
    public String getPolicyReason() { return policyReason; }
    public String getExecutionStatus() { return executionStatus; }
    public Map<String, Object> getResultSummaryJson() { return resultSummaryJson; }
    public String getErrorMessage() { return errorMessage; }
    public long getLatencyMs() { return latencyMs; }
    public Instant getCreatedAt() { return createdAt; }
}
