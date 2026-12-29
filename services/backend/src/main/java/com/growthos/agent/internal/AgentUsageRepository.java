package com.growthos.agent.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

interface AgentUsageRepository extends JpaRepository<AgentUsageEntity, UUID> {
    List<AgentUsageEntity> findByTenantIdOrderByRecordedAtDesc(UUID tenantId);

    @Query("SELECT COALESCE(SUM(u.inputTokens), 0), COALESCE(SUM(u.outputTokens), 0), COALESCE(SUM(u.estimatedCostMicros), 0) FROM AgentUsageEntity u WHERE u.tenantId = :tenantId")
    List<Object[]> summarizeTenantUsage(@Param("tenantId") UUID tenantId);
}
