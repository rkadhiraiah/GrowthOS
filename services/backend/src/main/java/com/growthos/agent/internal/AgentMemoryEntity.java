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
@Table(name = "agent_memory")
public class AgentMemoryEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "agent_key", nullable = false, length = 64)
    private String agentKey;

    @Column(name = "scope_key", nullable = false, length = 160)
    private String scopeKey;

    @Column(name = "memory_key", nullable = false, length = 120)
    private String memoryKey;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "content_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> contentJson;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AgentMemoryEntity() {}

    public AgentMemoryEntity(UUID id, UUID tenantId, String agentKey, String scopeKey, String memoryKey, Map<String, Object> contentJson, Instant expiresAt, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.agentKey = agentKey;
        this.scopeKey = scopeKey;
        this.memoryKey = memoryKey;
        this.contentJson = contentJson == null ? Map.of() : contentJson;
        this.expiresAt = expiresAt;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(Map<String, Object> contentJson, Instant expiresAt, Instant now) {
        this.contentJson = contentJson == null ? Map.of() : contentJson;
        this.expiresAt = expiresAt;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public String getAgentKey() { return agentKey; }
    public String getScopeKey() { return scopeKey; }
    public String getMemoryKey() { return memoryKey; }
    public Map<String, Object> getContentJson() { return contentJson; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
