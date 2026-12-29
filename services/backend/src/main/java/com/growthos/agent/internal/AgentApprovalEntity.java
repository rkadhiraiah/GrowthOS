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
@Table(name = "agent_approvals")
public class AgentApprovalEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "execution_id", nullable = false)
    private UUID executionId;

    @Column(name = "tool_call_id")
    private UUID toolCallId;

    @Column(name = "agent_key", nullable = false, length = 64)
    private String agentKey;

    @Column(name = "tool_name", nullable = false, length = 80)
    private String toolName;

    @Enumerated(EnumType.STRING)
    @Column(name = "permission_level", nullable = false, length = 32)
    private ToolPermissionLevel permissionLevel;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "parameters_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> parametersJson;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "parameters_sha256", nullable = false, length = 64)
    private String parametersSha256;

    @Column(name = "required_role", nullable = false, length = 48)
    private String requiredRole;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private ApprovalStatus status;

    @Column(name = "requested_by_user_id", nullable = false)
    private UUID requestedByUserId;

    @Column(name = "decided_by_user_id")
    private UUID decidedByUserId;

    @Column(name = "decision_note", length = 300)
    private String decisionNote;

    @Column(name = "executed_once", nullable = false)
    private boolean executedOnce;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "executed_at")
    private Instant executedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AgentApprovalEntity() {}

    public AgentApprovalEntity(
            UUID id, UUID tenantId, UUID executionId, UUID toolCallId, String agentKey,
            String toolName, ToolPermissionLevel permissionLevel,
            Map<String, Object> parametersJson, String parametersSha256,
            String requiredRole, UUID requestedByUserId, Instant expiresAt, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.executionId = executionId;
        this.toolCallId = toolCallId;
        this.agentKey = agentKey;
        this.toolName = toolName;
        this.permissionLevel = permissionLevel;
        this.parametersJson = parametersJson;
        this.parametersSha256 = parametersSha256;
        this.requiredRole = requiredRole;
        this.status = ApprovalStatus.PENDING;
        this.requestedByUserId = requestedByUserId;
        this.executedOnce = false;
        this.expiresAt = expiresAt;
        this.createdAt = now;
    }

    public void markExpired() {
        this.status = ApprovalStatus.EXPIRED;
    }

    public void approve(UUID actorUserId, String note, Instant now) {
        this.status = ApprovalStatus.APPROVED;
        this.decidedByUserId = actorUserId;
        this.decisionNote = note;
        this.decidedAt = now;
    }

    public void reject(UUID actorUserId, String note, Instant now) {
        this.status = ApprovalStatus.REJECTED;
        this.decidedByUserId = actorUserId;
        this.decisionNote = note;
        this.decidedAt = now;
    }

    public void markExecuted(Instant now) {
        this.executedOnce = true;
        this.executedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getExecutionId() { return executionId; }
    public UUID getToolCallId() { return toolCallId; }
    public String getAgentKey() { return agentKey; }
    public String getToolName() { return toolName; }
    public ToolPermissionLevel getPermissionLevel() { return permissionLevel; }
    public Map<String, Object> getParametersJson() { return parametersJson; }
    public String getParametersSha256() { return parametersSha256; }
    public String getRequiredRole() { return requiredRole; }
    public ApprovalStatus getStatus() { return status; }
    public UUID getRequestedByUserId() { return requestedByUserId; }
    public UUID getDecidedByUserId() { return decidedByUserId; }
    public String getDecisionNote() { return decisionNote; }
    public boolean isExecutedOnce() { return executedOnce; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getDecidedAt() { return decidedAt; }
    public Instant getExecutedAt() { return executedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
