package com.growthos.crm.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "customer_notes")
class CustomerNoteEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "author_user_id", nullable = false)
    private UUID authorUserId;

    @Column(nullable = false, columnDefinition = "text")
    private String body;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "archived_at")
    private Instant archivedAt;

    protected CustomerNoteEntity() {
    }

    CustomerNoteEntity(UUID id, UUID tenantId, UUID customerId, UUID authorUserId, String body, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.customerId = customerId;
        this.authorUserId = authorUserId;
        this.body = body;
        this.createdAt = now;
        this.updatedAt = now;
    }

    UUID getId() { return id; }
    UUID getTenantId() { return tenantId; }
    UUID getCustomerId() { return customerId; }
    UUID getAuthorUserId() { return authorUserId; }
    String getBody() { return body; }
    Instant getCreatedAt() { return createdAt; }
    Instant getUpdatedAt() { return updatedAt; }
    Instant getArchivedAt() { return archivedAt; }
    boolean isArchived() { return archivedAt != null; }

    void edit(String body, Instant now) {
        this.body = body;
        this.updatedAt = now;
    }

    void archive(Instant now) {
        this.archivedAt = now;
        this.updatedAt = now;
    }
}
