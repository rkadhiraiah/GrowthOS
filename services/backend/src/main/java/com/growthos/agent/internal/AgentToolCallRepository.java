package com.growthos.agent.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface AgentToolCallRepository extends JpaRepository<AgentToolCallEntity, UUID> {
    List<AgentToolCallEntity> findByTenantIdAndExecutionIdOrderByCreatedAtAsc(UUID tenantId, UUID executionId);
    Optional<AgentToolCallEntity> findByTenantIdAndId(UUID tenantId, UUID id);
}
