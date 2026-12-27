package com.growthos.crm.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "lead_assignment_history")
class LeadAssignmentHistoryEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "lead_id", nullable = false)
    private UUID leadId;

    @Column(name = "previous_assignee_id")
    private UUID previousAssigneeId;

    @Column(name = "new_assignee_id")
    private UUID newAssigneeId;

    @Column(name = "assigned_by_user_id", nullable = false)
    private UUID assignedByUserId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected LeadAssignmentHistoryEntity() {
    }

    LeadAssignmentHistoryEntity(
            UUID id,
            UUID tenantId,
            UUID leadId,
            UUID previousAssigneeId,
            UUID newAssigneeId,
            UUID assignedByUserId,
            Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.leadId = leadId;
        this.previousAssigneeId = previousAssigneeId;
        this.newAssigneeId = newAssigneeId;
        this.assignedByUserId = assignedByUserId;
        this.createdAt = now;
    }

    UUID getId() { return id; }
    UUID getPreviousAssigneeId() { return previousAssigneeId; }
    UUID getNewAssigneeId() { return newAssigneeId; }
    UUID getAssignedByUserId() { return assignedByUserId; }
    Instant getCreatedAt() { return createdAt; }
}
