package com.growthos.agent.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "agent_usage")
public class AgentUsageEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "execution_id", nullable = false)
    private UUID executionId;

    @Column(name = "model_provider", nullable = false, length = 48)
    private String modelProvider;

    @Column(name = "model_name", nullable = false, length = 120)
    private String modelName;

    @Column(name = "input_tokens", nullable = false)
    private int inputTokens;

    @Column(name = "output_tokens", nullable = false)
    private int outputTokens;

    @Column(name = "estimated_cost_micros", nullable = false)
    private long estimatedCostMicros;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "is_estimated", nullable = false)
    private boolean estimated;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    protected AgentUsageEntity() {}

    public AgentUsageEntity(
            UUID id, UUID tenantId, UUID executionId, String modelProvider, String modelName,
            int inputTokens, int outputTokens, long estimatedCostMicros, String currency, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.executionId = executionId;
        this.modelProvider = modelProvider;
        this.modelName = modelName;
        this.inputTokens = inputTokens;
        this.outputTokens = outputTokens;
        this.estimatedCostMicros = estimatedCostMicros;
        this.currency = currency;
        this.estimated = true;
        this.recordedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getExecutionId() { return executionId; }
    public String getModelProvider() { return modelProvider; }
    public String getModelName() { return modelName; }
    public int getInputTokens() { return inputTokens; }
    public int getOutputTokens() { return outputTokens; }
    public long getEstimatedCostMicros() { return estimatedCostMicros; }
    public String getCurrency() { return currency; }
    public boolean isEstimated() { return estimated; }
    public Instant getRecordedAt() { return recordedAt; }
}
