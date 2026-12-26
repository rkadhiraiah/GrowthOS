package com.growthos.tenant.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "branches")
class BranchEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(nullable = false, length = 40)
    private String code;

    @Column(nullable = false, length = 64)
    private String timezone;

    @Column(length = 24)
    private String phone;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected BranchEntity() {
    }

    BranchEntity(UUID id, UUID tenantId, String name, String code, String timezone, String phone, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.name = name;
        this.code = code;
        this.timezone = timezone;
        this.phone = phone;
        this.active = true;
        this.createdAt = now;
        this.updatedAt = now;
    }

    UUID getId() { return id; }
    UUID getTenantId() { return tenantId; }
    String getName() { return name; }
    String getCode() { return code; }
    String getTimezone() { return timezone; }
    String getPhone() { return phone; }
    boolean isActive() { return active; }
}
