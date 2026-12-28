package com.growthos.booking.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

interface ResourceTimeOffRepository extends JpaRepository<ResourceTimeOffEntity, UUID> {
    List<ResourceTimeOffEntity> findByTenantIdAndResourceIdOrderByStartAtAsc(UUID tenantId, UUID resourceId);

    @Query("""
            SELECT t FROM ResourceTimeOffEntity t
            WHERE t.tenantId = :tenantId AND t.resourceId = :resourceId
              AND t.startAt < :rangeEnd AND t.endAt > :rangeStart
            """)
    List<ResourceTimeOffEntity> findOverlapping(
            @Param("tenantId") UUID tenantId,
            @Param("resourceId") UUID resourceId,
            @Param("rangeStart") Instant rangeStart,
            @Param("rangeEnd") Instant rangeEnd
    );
}
