package com.growthos.agent.internal;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class AgentDtos {

    private AgentDtos() {}

    public record AgentDefinitionResponse(
            UUID id, String agentKey, String displayName, String description,
            String autonomyLevel, String modelProvider, String modelName,
            List<String> allowedTools, int maxToolCalls, int maxModelCalls,
            int maxTokensPerRun, int maxDurationSeconds, boolean requireApprovalWrites,
            boolean enabled, boolean mockMode, Instant updatedAt
    ) {}

    public record ToolDescriptorResponse(
            String name, String description, String permissionLevel,
            boolean requiresApprovalByDefault, Map<String, Object> inputSchema
    ) {}

    public record ExecutionResponse(
            UUID id, UUID agentDefinitionId, String agentKey, UUID actorUserId,
            UUID conversationId, String correlationId, String status,
            String userInputRedacted, String resultSummary,
            String errorCode, String errorMessage, String modelProviderUsed,
            int modelCallsCount, int toolCallsCount, int totalTokens,
            long durationMs, Instant startedAt, Instant completedAt,
            UUID pendingApprovalId
    ) {}

    public record ToolCallResponse(
            UUID id, UUID executionId, String toolName, String permissionLevel,
            Map<String, Object> argumentsJson, String argumentsSha256,
            String policyDecision, String policyReason, String executionStatus,
            Map<String, Object> resultSummaryJson, String errorMessage,
            long latencyMs, Instant createdAt
    ) {}

    public record ApprovalResponse(
            UUID id, UUID executionId, UUID toolCallId, String agentKey,
            String toolName, String permissionLevel,
            Map<String, Object> parametersJson, String parametersSha256,
            String requiredRole, String status,
            UUID requestedByUserId, UUID decidedByUserId, String decisionNote,
            boolean executedOnce, Instant expiresAt, Instant decidedAt, Instant executedAt,
            Instant createdAt
    ) {}

    public record MemoryEntryResponse(
            UUID id, String agentKey, String scopeKey, String memoryKey,
            Map<String, Object> contentJson, Instant expiresAt, Instant updatedAt
    ) {}

    public record UsageSummaryResponse(
            long totalExecutions, long waitingApprovalExecutions, long completedExecutions,
            long failedExecutions, long pendingApprovals,
            long totalInputTokens, long totalOutputTokens, long totalEstimatedCostMicros,
            String currency, boolean mockMode
    ) {}

    public record EvaluationResultResponse(
            UUID id, String agentKey, String caseKey, String scenarioName,
            String inputPrompt, String expectedStatus, String actualStatus,
            boolean passed, Map<String, Object> detailsJson, Instant createdAt
    ) {}
}
