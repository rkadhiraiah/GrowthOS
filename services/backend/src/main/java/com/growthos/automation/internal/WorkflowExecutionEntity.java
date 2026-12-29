package com.growthos.automation.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "workflow_executions")
public class WorkflowExecutionEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "workflow_id", nullable = false)
    private UUID workflowId;

    @Column(name = "trigger_event", nullable = false, length = 64)
    private String triggerEvent;

    @Column(name = "source_ref", length = 160)
    private String sourceRef;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(length = 400)
    private String summary;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected WorkflowExecutionEntity() {}

    public WorkflowExecutionEntity(UUID id, UUID tenantId, UUID workflowId, String triggerEvent, String sourceRef, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.workflowId = workflowId;
        this.triggerEvent = triggerEvent;
        this.sourceRef = sourceRef;
        this.status = "RUNNING";
        this.startedAt = now;
    }

    public void finish(String status, String summary, Instant now) {
        this.status = status;
        this.summary = summary;
        this.completedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getWorkflowId() { return workflowId; }
    public String getTriggerEvent() { return triggerEvent; }
    public String getSourceRef() { return sourceRef; }
    public String getStatus() { return status; }
    public String getSummary() { return summary; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getCompletedAt() { return completedAt; }
}
