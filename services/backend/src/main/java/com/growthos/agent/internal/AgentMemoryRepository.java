package com.growthos.agent.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface AgentMemoryRepository extends JpaRepository<AgentMemoryEntity, UUID> {
    List<AgentMemoryEntity> findByTenantIdAndAgentKeyAndScopeKeyOrderByUpdatedAtDesc(UUID tenantId, String agentKey, String scopeKey);
    Optional<AgentMemoryEntity> findByTenantIdAndAgentKeyAndScopeKeyAndMemoryKey(UUID tenantId, String agentKey, String scopeKey, String memoryKey);
}
