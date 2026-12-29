package com.growthos.agent.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface AgentDefinitionRepository extends JpaRepository<AgentDefinitionEntity, UUID> {
    List<AgentDefinitionEntity> findByTenantIdOrderByAgentKeyAsc(UUID tenantId);
    Optional<AgentDefinitionEntity> findByTenantIdAndId(UUID tenantId, UUID id);
    Optional<AgentDefinitionEntity> findByTenantIdAndAgentKey(UUID tenantId, String agentKey);
}
