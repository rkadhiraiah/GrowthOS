package com.growthos.agent.internal;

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
@Table(name = "agent_evaluations")
public class AgentEvaluationEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "agent_key", nullable = false, length = 64)
    private String agentKey;

    @Column(name = "case_key", nullable = false, length = 80)
    private String caseKey;

    @Column(name = "scenario_name", nullable = false, length = 160)
    private String scenarioName;

    @Column(name = "input_prompt", nullable = false)
    private String inputPrompt;

    @Column(name = "expected_status", nullable = false, length = 64)
    private String expectedStatus;

    @Column(name = "actual_status", nullable = false, length = 64)
    private String actualStatus;

    @Column(nullable = false)
    private boolean passed;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "details_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> detailsJson;

    @Column(name = "evaluated_by", nullable = false)
    private UUID evaluatedBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AgentEvaluationEntity() {}

    public AgentEvaluationEntity(
            UUID id, UUID tenantId, String agentKey, String caseKey, String scenarioName,
            String inputPrompt, String expectedStatus, String actualStatus, boolean passed,
            Map<String, Object> detailsJson, UUID evaluatedBy, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.agentKey = agentKey;
        this.caseKey = caseKey;
        this.scenarioName = scenarioName;
        this.inputPrompt = inputPrompt;
        this.expectedStatus = expectedStatus;
        this.actualStatus = actualStatus;
        this.passed = passed;
        this.detailsJson = detailsJson == null ? Map.of() : detailsJson;
        this.evaluatedBy = evaluatedBy;
        this.createdAt = now;
    }

    public UUID getId() { return id; }
    public String getAgentKey() { return agentKey; }
    public String getCaseKey() { return caseKey; }
    public String getScenarioName() { return scenarioName; }
    public String getInputPrompt() { return inputPrompt; }
    public String getExpectedStatus() { return expectedStatus; }
    public String getActualStatus() { return actualStatus; }
    public boolean isPassed() { return passed; }
    public Map<String, Object> getDetailsJson() { return detailsJson; }
    public Instant getCreatedAt() { return createdAt; }
}
