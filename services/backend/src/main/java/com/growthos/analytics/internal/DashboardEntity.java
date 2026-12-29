package com.growthos.analytics.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "dashboards")
class DashboardEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "owner_user_id", nullable = false)
    private UUID ownerUserId;

    @Column(name = "template_key", length = 64)
    private String templateKey;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(length = 400)
    private String description;

    @Column(nullable = false, length = 24)
    private String visibility;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "allowed_roles_json", nullable = false, columnDefinition = "jsonb")
    private List<String> allowedRolesJson;

    @Column(name = "is_default", nullable = false)
    private boolean isDefault;

    @Version
    private long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "archived_at")
    private Instant archivedAt;

    protected DashboardEntity() {}

    DashboardEntity(
            UUID id, UUID tenantId, UUID ownerUserId, String templateKey, String name,
            String description, String visibility, List<String> allowedRolesJson,
            boolean isDefault, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.ownerUserId = ownerUserId;
        this.templateKey = templateKey;
        this.name = name;
        this.description = description;
        this.visibility = visibility;
        this.allowedRolesJson = allowedRolesJson == null ? List.of() : allowedRolesJson;
        this.isDefault = isDefault;
        this.createdAt = now;
        this.updatedAt = now;
    }

    void update(String name, String description, String visibility, List<String> allowedRoles, Boolean isDefault, Instant now) {
        if (name != null) this.name = name;
        if (description != null) this.description = description;
        if (visibility != null) this.visibility = visibility;
        if (allowedRoles != null) this.allowedRolesJson = allowedRoles;
        if (isDefault != null) this.isDefault = isDefault;
        this.updatedAt = now;
    }

    void setDefault(boolean val, Instant now) { this.isDefault = val; this.updatedAt = now; }

    UUID getId() { return id; }
    UUID getTenantId() { return tenantId; }
    UUID getOwnerUserId() { return ownerUserId; }
    String getTemplateKey() { return templateKey; }
    String getName() { return name; }
    String getDescription() { return description; }
    String getVisibility() { return visibility; }
    List<String> getAllowedRolesJson() { return allowedRolesJson; }
    boolean isDefault() { return isDefault; }
    long getVersion() { return version; }
    Instant getCreatedAt() { return createdAt; }
    Instant getUpdatedAt() { return updatedAt; }
}
