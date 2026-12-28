package com.growthos.booking.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "staff_resources")
public class StaffResourceEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "branch_id", nullable = false)
    private UUID branchId;

    @Column(name = "user_id")
    private UUID userId;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(name = "role_title", length = 120)
    private String roleTitle;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "archived_at")
    private Instant archivedAt;

    protected StaffResourceEntity() {}

    public StaffResourceEntity(UUID id, UUID tenantId, UUID branchId, UUID userId, String name, String roleTitle, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.branchId = branchId;
        this.userId = userId;
        this.name = name;
        this.roleTitle = roleTitle;
        this.active = true;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(String name, String roleTitle, UUID userId, boolean active, Instant now) {
        this.name = name;
        this.roleTitle = roleTitle;
        this.userId = userId;
        this.active = active;
        if (!active && this.archivedAt == null) {
            this.archivedAt = now;
        } else if (active) {
            this.archivedAt = null;
        }
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getBranchId() { return branchId; }
    public UUID getUserId() { return userId; }
    public String getName() { return name; }
    public String getRoleTitle() { return roleTitle; }
    public boolean isActive() { return active; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getArchivedAt() { return archivedAt; }
}
