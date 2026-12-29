package com.growthos.agent.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface AgentEvaluationRepository extends JpaRepository<AgentEvaluationEntity, UUID> {
    List<AgentEvaluationEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
}
