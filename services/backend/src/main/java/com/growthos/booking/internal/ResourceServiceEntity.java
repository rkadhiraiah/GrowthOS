package com.growthos.booking.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "resource_services")
@IdClass(ResourceServiceEntity.Key.class)
public class ResourceServiceEntity {

    @Id
    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Id
    @Column(name = "resource_id", nullable = false)
    private UUID resourceId;

    @Id
    @Column(name = "service_id", nullable = false)
    private UUID serviceId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ResourceServiceEntity() {}

    public ResourceServiceEntity(UUID tenantId, UUID resourceId, UUID serviceId, Instant now) {
        this.tenantId = tenantId;
        this.resourceId = resourceId;
        this.serviceId = serviceId;
        this.createdAt = now;
    }

    public UUID getTenantId() { return tenantId; }
    public UUID getResourceId() { return resourceId; }
    public UUID getServiceId() { return serviceId; }
    public Instant getCreatedAt() { return createdAt; }

    public static class Key implements Serializable {
        private UUID tenantId;
        private UUID resourceId;
        private UUID serviceId;

        public Key() {}

        public Key(UUID tenantId, UUID resourceId, UUID serviceId) {
            this.tenantId = tenantId;
            this.resourceId = resourceId;
            this.serviceId = serviceId;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Key key)) return false;
            return Objects.equals(tenantId, key.tenantId)
                    && Objects.equals(resourceId, key.resourceId)
                    && Objects.equals(serviceId, key.serviceId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(tenantId, resourceId, serviceId);
        }
    }
}
