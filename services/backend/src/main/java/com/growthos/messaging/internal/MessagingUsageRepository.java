package com.growthos.messaging.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

interface MessagingUsageRepository extends JpaRepository<MessagingUsageEntity, UUID> {
    boolean existsByTenantIdAndMessageId(UUID tenantId, UUID messageId);

    @Query("SELECT u.currency, COALESCE(SUM(u.unitCostMinor), 0) FROM MessagingUsageEntity u " +
            "WHERE u.tenantId = :tenantId GROUP BY u.currency ORDER BY u.currency")
    List<Object[]> sumEstimatedCostByCurrency(@Param("tenantId") UUID tenantId);
}
