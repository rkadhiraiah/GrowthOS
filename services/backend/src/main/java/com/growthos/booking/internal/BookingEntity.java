package com.growthos.booking.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "bookings")
public class BookingEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "branch_id", nullable = false)
    private UUID branchId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "service_id", nullable = false)
    private UUID serviceId;

    @Column(name = "resource_id", nullable = false)
    private UUID resourceId;

    @Column(name = "booking_ref", nullable = false, length = 32)
    private String bookingRef;

    @Column(name = "start_at", nullable = false)
    private Instant startAt;

    @Column(name = "end_at", nullable = false)
    private Instant endAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private BookingStatus status;

    @Column(name = "price_minor_units", nullable = false)
    private long priceMinorUnits;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency;

    @Column(length = 500)
    private String notes;

    @Column(name = "idempotency_key", length = 160)
    private String idempotencyKey;

    @Column(name = "created_by_user_id", nullable = false)
    private UUID createdByUserId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected BookingEntity() {}

    public BookingEntity(
            UUID id, UUID tenantId, UUID branchId, UUID customerId, UUID serviceId, UUID resourceId,
            String bookingRef, Instant startAt, Instant endAt, BookingStatus status,
            long priceMinorUnits, String currency, String notes, String idempotencyKey,
            UUID createdByUserId, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.branchId = branchId;
        this.customerId = customerId;
        this.serviceId = serviceId;
        this.resourceId = resourceId;
        this.bookingRef = bookingRef;
        this.startAt = startAt;
        this.endAt = endAt;
        this.status = status;
        this.priceMinorUnits = priceMinorUnits;
        this.currency = currency;
        this.notes = notes;
        this.idempotencyKey = idempotencyKey;
        this.createdByUserId = createdByUserId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void updateStatus(BookingStatus nextStatus, Instant now) {
        this.status = nextStatus;
        this.updatedAt = now;
    }

    public void reschedule(UUID newResourceId, Instant newStartAt, Instant newEndAt, Instant now) {
        this.resourceId = newResourceId;
        this.startAt = newStartAt;
        this.endAt = newEndAt;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getBranchId() { return branchId; }
    public UUID getCustomerId() { return customerId; }
    public UUID getServiceId() { return serviceId; }
    public UUID getResourceId() { return resourceId; }
    public String getBookingRef() { return bookingRef; }
    public Instant getStartAt() { return startAt; }
    public Instant getEndAt() { return endAt; }
    public BookingStatus getStatus() { return status; }
    public long getPriceMinorUnits() { return priceMinorUnits; }
    public String getCurrency() { return currency; }
    public String getNotes() { return notes; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public UUID getCreatedByUserId() { return createdByUserId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
