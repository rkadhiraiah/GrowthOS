package com.growthos.crm.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "leads")
class LeadEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "customer_id")
    private UUID customerId;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(columnDefinition = "text")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private LeadStatus status;

    @Column(length = 80)
    private String source;

    @Column(name = "estimated_value", precision = 14, scale = 2)
    private BigDecimal estimatedValue;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "assigned_to")
    private UUID assignedTo;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    protected LeadEntity() {
    }

    LeadEntity(
            UUID id,
            UUID tenantId,
            UUID customerId,
            String title,
            String description,
            String source,
            BigDecimal estimatedValue,
            String currency,
            UUID assignedTo,
            Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.customerId = customerId;
        this.title = title;
        this.description = description;
        this.status = LeadStatus.NEW;
        this.source = source;
        this.estimatedValue = estimatedValue;
        this.currency = currency;
        this.assignedTo = assignedTo;
        this.createdAt = now;
        this.updatedAt = now;
    }

    UUID getId() { return id; }
    UUID getTenantId() { return tenantId; }
    UUID getCustomerId() { return customerId; }
    String getTitle() { return title; }
    String getDescription() { return description; }
    LeadStatus getStatus() { return status; }
    String getSource() { return source; }
    BigDecimal getEstimatedValue() { return estimatedValue; }
    String getCurrency() { return currency; }
    UUID getAssignedTo() { return assignedTo; }
    Instant getCreatedAt() { return createdAt; }
    Instant getUpdatedAt() { return updatedAt; }
    Instant getClosedAt() { return closedAt; }

    void updateDetails(UUID customerId, String title, String description, String source, BigDecimal estimatedValue, String currency, Instant now) {
        this.customerId = customerId;
        this.title = title;
        this.description = description;
        this.source = source;
        this.estimatedValue = estimatedValue;
        this.currency = currency;
        this.updatedAt = now;
    }

    void changeStatus(LeadStatus newStatus, Instant now) {
        this.status = newStatus;
        this.updatedAt = now;
        if (newStatus.isClosed()) {
            this.closedAt = now;
        }
    }

    void assignTo(UUID assigneeId, Instant now) {
        this.assignedTo = assigneeId;
        this.updatedAt = now;
    }
}
