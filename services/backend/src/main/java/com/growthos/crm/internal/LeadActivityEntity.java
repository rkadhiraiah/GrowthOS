package com.growthos.crm.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "lead_activities")
class LeadActivityEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "lead_id", nullable = false)
    private UUID leadId;

    @Enumerated(EnumType.STRING)
    @Column(name = "activity_type", nullable = false, length = 48)
    private LeadActivityType activityType;

    @Column(name = "actor_user_id", nullable = false)
    private UUID actorUserId;

    @Column(nullable = false, length = 300)
    private String summary;

    @Column(name = "previous_value", length = 120)
    private String previousValue;

    @Column(name = "new_value", length = 120)
    private String newValue;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadata_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> metadata;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected LeadActivityEntity() {
    }

    LeadActivityEntity(
            UUID id,
            UUID tenantId,
            UUID leadId,
            LeadActivityType activityType,
            UUID actorUserId,
            String summary,
            String previousValue,
            String newValue,
            Map<String, Object> metadata,
            Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.leadId = leadId;
        this.activityType = activityType;
        this.actorUserId = actorUserId;
        this.summary = summary;
        this.previousValue = previousValue;
        this.newValue = newValue;
        this.metadata = metadata == null ? Map.of() : Map.copyOf(metadata);
        this.createdAt = now;
    }

    UUID getId() { return id; }
    LeadActivityType getActivityType() { return activityType; }
    UUID getActorUserId() { return actorUserId; }
    String getSummary() { return summary; }
    String getPreviousValue() { return previousValue; }
    String getNewValue() { return newValue; }
    Map<String, Object> getMetadata() { return metadata; }
    Instant getCreatedAt() { return createdAt; }
}
