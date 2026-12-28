package com.growthos.booking.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface BookingRescheduleHistoryRepository extends JpaRepository<BookingRescheduleHistoryEntity, UUID> {
    List<BookingRescheduleHistoryEntity> findByTenantIdAndBookingIdOrderByCreatedAtAsc(UUID tenantId, UUID bookingId);
    long countByTenantIdAndBookingId(UUID tenantId, UUID bookingId);
}
