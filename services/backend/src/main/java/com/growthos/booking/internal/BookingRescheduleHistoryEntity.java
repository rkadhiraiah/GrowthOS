package com.growthos.booking.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "booking_reschedule_history")
public class BookingRescheduleHistoryEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "booking_id", nullable = false)
    private UUID bookingId;

    @Column(name = "previous_resource_id", nullable = false)
    private UUID previousResourceId;

    @Column(name = "new_resource_id", nullable = false)
    private UUID newResourceId;

    @Column(name = "previous_start_at", nullable = false)
    private Instant previousStartAt;

    @Column(name = "previous_end_at", nullable = false)
    private Instant previousEndAt;

    @Column(name = "new_start_at", nullable = false)
    private Instant newStartAt;

    @Column(name = "new_end_at", nullable = false)
    private Instant newEndAt;

    @Column(name = "actor_user_id", nullable = false)
    private UUID actorUserId;

    @Column(length = 300)
    private String reason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected BookingRescheduleHistoryEntity() {}

    public BookingRescheduleHistoryEntity(
            UUID id, UUID tenantId, UUID bookingId, UUID previousResourceId, UUID newResourceId,
            Instant previousStartAt, Instant previousEndAt, Instant newStartAt, Instant newEndAt,
            UUID actorUserId, String reason, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.bookingId = bookingId;
        this.previousResourceId = previousResourceId;
        this.newResourceId = newResourceId;
        this.previousStartAt = previousStartAt;
        this.previousEndAt = previousEndAt;
        this.newStartAt = newStartAt;
        this.newEndAt = newEndAt;
        this.actorUserId = actorUserId;
        this.reason = reason;
        this.createdAt = now;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getBookingId() { return bookingId; }
    public UUID getPreviousResourceId() { return previousResourceId; }
    public UUID getNewResourceId() { return newResourceId; }
    public Instant getPreviousStartAt() { return previousStartAt; }
    public Instant getPreviousEndAt() { return previousEndAt; }
    public Instant getNewStartAt() { return newStartAt; }
    public Instant getNewEndAt() { return newEndAt; }
    public UUID getActorUserId() { return actorUserId; }
    public String getReason() { return reason; }
    public Instant getCreatedAt() { return createdAt; }
}
