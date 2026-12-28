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
@Table(name = "service_branch_availability")
@IdClass(ServiceBranchAvailabilityEntity.Key.class)
public class ServiceBranchAvailabilityEntity {

    @Id
    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Id
    @Column(name = "service_id", nullable = false)
    private UUID serviceId;

    @Id
    @Column(name = "branch_id", nullable = false)
    private UUID branchId;

    @Column(nullable = false)
    private boolean available;

    @Column(name = "override_price_minor_units")
    private Long overridePriceMinorUnits;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ServiceBranchAvailabilityEntity() {}

    public ServiceBranchAvailabilityEntity(UUID tenantId, UUID serviceId, UUID branchId, boolean available, Long overridePriceMinorUnits, Instant now) {
        this.tenantId = tenantId;
        this.serviceId = serviceId;
        this.branchId = branchId;
        this.available = available;
        this.overridePriceMinorUnits = overridePriceMinorUnits;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(boolean available, Long overridePriceMinorUnits, Instant now) {
        this.available = available;
        this.overridePriceMinorUnits = overridePriceMinorUnits;
        this.updatedAt = now;
    }

    public UUID getTenantId() { return tenantId; }
    public UUID getServiceId() { return serviceId; }
    public UUID getBranchId() { return branchId; }
    public boolean isAvailable() { return available; }
    public Long getOverridePriceMinorUnits() { return overridePriceMinorUnits; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public static class Key implements Serializable {
        private UUID tenantId;
        private UUID serviceId;
        private UUID branchId;

        public Key() {}

        public Key(UUID tenantId, UUID serviceId, UUID branchId) {
            this.tenantId = tenantId;
            this.serviceId = serviceId;
            this.branchId = branchId;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Key key)) return false;
            return Objects.equals(tenantId, key.tenantId)
                    && Objects.equals(serviceId, key.serviceId)
                    && Objects.equals(branchId, key.branchId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(tenantId, serviceId, branchId);
        }
    }
}
