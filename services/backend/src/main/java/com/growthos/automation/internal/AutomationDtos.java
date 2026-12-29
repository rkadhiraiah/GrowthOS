package com.growthos.automation.internal;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class AutomationDtos {

    private AutomationDtos() {}

    public record WorkflowResponse(
            UUID id, String name, String description, String triggerEvent,
            Map<String, Object> conditionsJson, List<Map<String, Object>> actionsJson,
            boolean enabled, Instant createdAt
    ) {}

    public record WorkflowExecutionResponse(
            UUID id, UUID workflowId, String triggerEvent, String sourceRef,
            String status, String summary, Instant startedAt, Instant completedAt
    ) {}

    public record WorkflowStepResponse(
            UUID id, UUID executionId, int stepIndex, String actionType,
            String status, Map<String, Object> detailsJson, String errorMessage, Instant executedAt
    ) {}
}
