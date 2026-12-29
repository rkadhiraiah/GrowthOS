package com.growthos.agent.internal;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

interface AgentExecutionRepository extends JpaRepository<AgentExecutionEntity, UUID> {
    Optional<AgentExecutionEntity> findByTenantIdAndId(UUID tenantId, UUID id);
    Optional<AgentExecutionEntity> findByTenantIdAndIdempotencyKey(UUID tenantId, String idempotencyKey);
    Page<AgentExecutionEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);
    long countByTenantId(UUID tenantId);
    long countByTenantIdAndStatus(UUID tenantId, AgentExecutionStatus status);
}
