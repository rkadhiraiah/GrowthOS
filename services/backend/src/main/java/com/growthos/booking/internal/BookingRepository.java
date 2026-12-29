package com.growthos.booking.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface BookingRepository extends JpaRepository<BookingEntity, UUID>, JpaSpecificationExecutor<BookingEntity> {

    Optional<BookingEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    Optional<BookingEntity> findByTenantIdAndIdempotencyKey(UUID tenantId, String idempotencyKey);

    @Query("""
            SELECT b FROM BookingEntity b
            WHERE b.tenantId = :tenantId
              AND b.resourceId = :resourceId
              AND b.status IN ('PENDING', 'CONFIRMED')
              AND b.startAt < :rangeEnd AND b.endAt > :rangeStart
              AND (:excludeId IS NULL OR b.id <> :excludeId)
            """)
    List<BookingEntity> findOverlappingActive(
            @Param("tenantId") UUID tenantId,
            @Param("resourceId") UUID resourceId,
            @Param("rangeStart") Instant rangeStart,
            @Param("rangeEnd") Instant rangeEnd,
            @Param("excludeId") UUID excludeId
    );

    long countByTenantId(UUID tenantId);
    long countByTenantIdAndStatus(UUID tenantId, BookingStatus status);

    @Query("""
            SELECT TRIM(b.currency), COALESCE(SUM(b.priceMinorUnits), 0)
            FROM BookingEntity b
            WHERE b.tenantId = :tenantId AND b.status IN ('CONFIRMED', 'COMPLETED')
            GROUP BY TRIM(b.currency)
            ORDER BY TRIM(b.currency)
            """)
    List<Object[]> sumConfirmedRevenueByCurrency(@Param("tenantId") UUID tenantId);
}
