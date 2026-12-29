package com.growthos.automation.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "workflow_definitions")
public class WorkflowDefinitionEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(length = 400)
    private String description;

    @Column(name = "trigger_event", nullable = false, length = 64)
    private String triggerEvent;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "conditions_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> conditionsJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "actions_json", nullable = false, columnDefinition = "jsonb")
    private List<Map<String, Object>> actionsJson;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected WorkflowDefinitionEntity() {}

    public WorkflowDefinitionEntity(
            UUID id, UUID tenantId, String name, String description, String triggerEvent,
            Map<String, Object> conditionsJson, List<Map<String, Object>> actionsJson,
            boolean enabled, UUID createdBy, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.name = name;
        this.description = description;
        this.triggerEvent = triggerEvent;
        this.conditionsJson = conditionsJson == null ? Map.of() : conditionsJson;
        this.actionsJson = actionsJson == null ? List.of() : actionsJson;
        this.enabled = enabled;
        this.createdBy = createdBy;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void setEnabled(boolean enabled, Instant now) { this.enabled = enabled; this.updatedAt = now; }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getTriggerEvent() { return triggerEvent; }
    public Map<String, Object> getConditionsJson() { return conditionsJson; }
    public List<Map<String, Object>> getActionsJson() { return actionsJson; }
    public boolean isEnabled() { return enabled; }
    public Instant getCreatedAt() { return createdAt; }
}
