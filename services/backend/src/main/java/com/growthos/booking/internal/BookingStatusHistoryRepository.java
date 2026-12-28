package com.growthos.booking.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface BookingStatusHistoryRepository extends JpaRepository<BookingStatusHistoryEntity, UUID> {
    List<BookingStatusHistoryEntity> findByTenantIdAndBookingIdOrderByCreatedAtAsc(UUID tenantId, UUID bookingId);
}
