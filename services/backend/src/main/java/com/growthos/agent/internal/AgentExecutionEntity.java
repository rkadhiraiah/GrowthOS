package com.growthos.agent.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "agent_executions")
public class AgentExecutionEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "agent_definition_id", nullable = false)
    private UUID agentDefinitionId;

    @Column(name = "actor_user_id", nullable = false)
    private UUID actorUserId;

    @Column(name = "conversation_id")
    private UUID conversationId;

    @Column(name = "idempotency_key", length = 160)
    private String idempotencyKey;

    @Column(name = "correlation_id", length = 120)
    private String correlationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private AgentExecutionStatus status;

    @Column(name = "user_input_redacted", nullable = false)
    private String userInputRedacted;

    @Column(name = "result_summary")
    private String resultSummary;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @Column(name = "error_message", length = 400)
    private String errorMessage;

    @Column(name = "model_provider_used", nullable = false, length = 48)
    private String modelProviderUsed;

    @Column(name = "model_calls_count", nullable = false)
    private int modelCallsCount;

    @Column(name = "tool_calls_count", nullable = false)
    private int toolCallsCount;

    @Column(name = "total_tokens", nullable = false)
    private int totalTokens;

    @Column(name = "duration_ms", nullable = false)
    private long durationMs;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AgentExecutionEntity() {}

    public AgentExecutionEntity(
            UUID id, UUID tenantId, UUID agentDefinitionId, UUID actorUserId, UUID conversationId,
            String idempotencyKey, String correlationId, String userInputRedacted,
            String modelProviderUsed, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.agentDefinitionId = agentDefinitionId;
        this.actorUserId = actorUserId;
        this.conversationId = conversationId;
        this.idempotencyKey = idempotencyKey;
        this.correlationId = correlationId;
        this.status = AgentExecutionStatus.CREATED;
        this.userInputRedacted = userInputRedacted;
        this.modelProviderUsed = modelProviderUsed;
        this.startedAt = now;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void markRunning(Instant now) {
        this.status = AgentExecutionStatus.RUNNING;
        this.updatedAt = now;
    }

    public void incrementModelCall(int tokens, Instant now) {
        this.modelCallsCount++;
        this.totalTokens += Math.max(0, tokens);
        this.updatedAt = now;
    }

    public void incrementToolCall(Instant now) {
        this.toolCallsCount++;
        this.updatedAt = now;
    }

    public void markWaitingApproval(String summary, long durationMs, Instant now) {
        this.status = AgentExecutionStatus.WAITING_FOR_APPROVAL;
        this.resultSummary = summary;
        this.durationMs = durationMs;
        this.updatedAt = now;
    }

    public void markCompleted(String summary, long durationMs, Instant now) {
        this.status = AgentExecutionStatus.COMPLETED;
        this.resultSummary = summary;
        this.durationMs = durationMs;
        this.completedAt = now;
        this.updatedAt = now;
    }

    public void markFailed(String errorCode, String errorMessage, long durationMs, Instant now) {
        this.status = AgentExecutionStatus.FAILED;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage == null ? null : errorMessage.substring(0, Math.min(390, errorMessage.length()));
        this.durationMs = durationMs;
        this.completedAt = now;
        this.updatedAt = now;
    }

    public void markCancelled(String summary, Instant now) {
        this.status = AgentExecutionStatus.CANCELLED;
        this.resultSummary = summary;
        this.completedAt = now;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getAgentDefinitionId() { return agentDefinitionId; }
    public UUID getActorUserId() { return actorUserId; }
    public UUID getConversationId() { return conversationId; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getCorrelationId() { return correlationId; }
    public AgentExecutionStatus getStatus() { return status; }
    public String getUserInputRedacted() { return userInputRedacted; }
    public String getResultSummary() { return resultSummary; }
    public String getErrorCode() { return errorCode; }
    public String getErrorMessage() { return errorMessage; }
    public String getModelProviderUsed() { return modelProviderUsed; }
    public int getModelCallsCount() { return modelCallsCount; }
    public int getToolCallsCount() { return toolCallsCount; }
    public int getTotalTokens() { return totalTokens; }
    public long getDurationMs() { return durationMs; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
