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
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "agent_definitions")
public class AgentDefinitionEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "agent_key", nullable = false, length = 64)
    private String agentKey;

    @Column(name = "display_name", nullable = false, length = 160)
    private String displayName;

    @Column(length = 400)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "autonomy_level", nullable = false, length = 8)
    private AutonomyLevel autonomyLevel;

    @Column(name = "model_provider", nullable = false, length = 48)
    private String modelProvider;

    @Column(name = "model_name", nullable = false, length = 120)
    private String modelName;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "allowed_tools_json", nullable = false, columnDefinition = "jsonb")
    private List<String> allowedTools;

    @Column(name = "max_tool_calls", nullable = false)
    private int maxToolCalls;

    @Column(name = "max_model_calls", nullable = false)
    private int maxModelCalls;

    @Column(name = "max_tokens_per_run", nullable = false)
    private int maxTokensPerRun;

    @Column(name = "max_duration_seconds", nullable = false)
    private int maxDurationSeconds;

    @Column(name = "require_approval_writes", nullable = false)
    private boolean requireApprovalWrites;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AgentDefinitionEntity() {}

    public AgentDefinitionEntity(
            UUID id, UUID tenantId, String agentKey, String displayName, String description,
            AutonomyLevel autonomyLevel, String modelProvider, String modelName,
            List<String> allowedTools, int maxToolCalls, int maxModelCalls,
            int maxTokensPerRun, int maxDurationSeconds, boolean requireApprovalWrites,
            boolean enabled, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.agentKey = agentKey;
        this.displayName = displayName;
        this.description = description;
        this.autonomyLevel = autonomyLevel;
        this.modelProvider = modelProvider;
        this.modelName = modelName;
        this.allowedTools = List.copyOf(allowedTools);
        this.maxToolCalls = maxToolCalls;
        this.maxModelCalls = maxModelCalls;
        this.maxTokensPerRun = maxTokensPerRun;
        this.maxDurationSeconds = maxDurationSeconds;
        this.requireApprovalWrites = requireApprovalWrites;
        this.enabled = enabled;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void updateConfig(
            Boolean enabled, AutonomyLevel autonomyLevel, String modelProvider,
            List<String> allowedTools, Integer maxToolCalls, Integer maxTokensPerRun,
            Boolean requireApprovalWrites, Instant now
    ) {
        if (enabled != null) this.enabled = enabled;
        if (autonomyLevel != null) this.autonomyLevel = autonomyLevel;
        if (modelProvider != null && !modelProvider.isBlank()) this.modelProvider = modelProvider.trim().toLowerCase();
        if (allowedTools != null) this.allowedTools = List.copyOf(allowedTools);
        if (maxToolCalls != null && maxToolCalls > 0) this.maxToolCalls = maxToolCalls;
        if (maxTokensPerRun != null && maxTokensPerRun > 0) this.maxTokensPerRun = maxTokensPerRun;
        if (requireApprovalWrites != null) this.requireApprovalWrites = requireApprovalWrites;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public String getAgentKey() { return agentKey; }
    public String getDisplayName() { return displayName; }
    public String getDescription() { return description; }
    public AutonomyLevel getAutonomyLevel() { return autonomyLevel; }
    public String getModelProvider() { return modelProvider; }
    public String getModelName() { return modelName; }
    public List<String> getAllowedTools() { return allowedTools; }
    public int getMaxToolCalls() { return maxToolCalls; }
    public int getMaxModelCalls() { return maxModelCalls; }
    public int getMaxTokensPerRun() { return maxTokensPerRun; }
    public int getMaxDurationSeconds() { return maxDurationSeconds; }
    public boolean isRequireApprovalWrites() { return requireApprovalWrites; }
    public boolean isEnabled() { return enabled; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
