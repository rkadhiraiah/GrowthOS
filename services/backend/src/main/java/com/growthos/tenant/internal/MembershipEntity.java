package com.growthos.tenant.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "memberships")
class MembershipEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "role_code", nullable = false, length = 48)
    private RoleCode roleCode;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "branch_scope_json", nullable = false, columnDefinition = "jsonb")
    private List<String> branchScope;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MembershipEntity() {
    }

    MembershipEntity(UUID id, UUID tenantId, UUID userId, RoleCode roleCode, List<String> branchScope, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.userId = userId;
        this.roleCode = roleCode;
        this.branchScope = branchScope == null || branchScope.isEmpty() ? List.of("ALL") : List.copyOf(branchScope);
        this.status = "ACTIVE";
        this.createdAt = now;
        this.updatedAt = now;
    }

    UUID getId() { return id; }
    UUID getTenantId() { return tenantId; }
    UUID getUserId() { return userId; }
    RoleCode getRoleCode() { return roleCode; }
    List<String> getBranchScope() { return branchScope; }
    String getStatus() { return status; }

    void update(RoleCode newRole, String newStatus, List<String> newScope, Instant now) {
        if (newRole != null) {
            this.roleCode = newRole;
        }
        if (newStatus != null) {
            this.status = newStatus;
        }
        if (newScope != null && !newScope.isEmpty()) {
            this.branchScope = List.copyOf(newScope);
        }
        this.updatedAt = now;
    }
}
