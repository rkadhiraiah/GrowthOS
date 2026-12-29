package com.growthos.automation.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "workflow_steps")
public class WorkflowStepEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "execution_id", nullable = false)
    private UUID executionId;

    @Column(name = "step_index", nullable = false)
    private int stepIndex;

    @Column(name = "action_type", nullable = false, length = 48)
    private String actionType;

    @Column(nullable = false, length = 24)
    private String status;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "details_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> detailsJson;

    @Column(name = "error_message", length = 300)
    private String errorMessage;

    @Column(name = "executed_at", nullable = false)
    private Instant executedAt;

    protected WorkflowStepEntity() {}

    public WorkflowStepEntity(UUID id, UUID tenantId, UUID executionId, int stepIndex, String actionType, String status, Map<String, Object> detailsJson, String errorMessage, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.executionId = executionId;
        this.stepIndex = stepIndex;
        this.actionType = actionType;
        this.status = status;
        this.detailsJson = detailsJson == null ? Map.of() : detailsJson;
        this.errorMessage = errorMessage;
        this.executedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getExecutionId() { return executionId; }
    public int getStepIndex() { return stepIndex; }
    public String getActionType() { return actionType; }
    public String getStatus() { return status; }
    public Map<String, Object> getDetailsJson() { return detailsJson; }
    public String getErrorMessage() { return errorMessage; }
    public Instant getExecutedAt() { return executedAt; }
}
