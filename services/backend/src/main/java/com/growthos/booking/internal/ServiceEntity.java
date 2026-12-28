package com.growthos.booking.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "services")
public class ServiceEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "category_id")
    private UUID categoryId;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(length = 500)
    private String description;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    @Column(name = "buffer_minutes", nullable = false)
    private int bufferMinutes;

    @Column(name = "price_minor_units", nullable = false)
    private long priceMinorUnits;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "archived_at")
    private Instant archivedAt;

    protected ServiceEntity() {}

    public ServiceEntity(
            UUID id, UUID tenantId, UUID categoryId, String name, String description,
            int durationMinutes, int bufferMinutes, long priceMinorUnits, String currency, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.categoryId = categoryId;
        this.name = name;
        this.description = description;
        this.durationMinutes = durationMinutes;
        this.bufferMinutes = bufferMinutes;
        this.priceMinorUnits = priceMinorUnits;
        this.currency = currency;
        this.active = true;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(
            UUID categoryId, String name, String description,
            int durationMinutes, int bufferMinutes, long priceMinorUnits, String currency, Instant now
    ) {
        this.categoryId = categoryId;
        this.name = name;
        this.description = description;
        this.durationMinutes = durationMinutes;
        this.bufferMinutes = bufferMinutes;
        this.priceMinorUnits = priceMinorUnits;
        this.currency = currency;
        this.updatedAt = now;
    }

    public void archive(Instant now) {
        this.active = false;
        this.archivedAt = now;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getCategoryId() { return categoryId; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public int getDurationMinutes() { return durationMinutes; }
    public int getBufferMinutes() { return bufferMinutes; }
    public long getPriceMinorUnits() { return priceMinorUnits; }
    public String getCurrency() { return currency; }
    public boolean isActive() { return active; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getArchivedAt() { return archivedAt; }
}
