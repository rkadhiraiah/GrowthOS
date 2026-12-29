package com.growthos.agent.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface AgentApprovalRepository extends JpaRepository<AgentApprovalEntity, UUID> {
    List<AgentApprovalEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
    List<AgentApprovalEntity> findByTenantIdAndStatusOrderByExpiresAtAsc(UUID tenantId, ApprovalStatus status);
    Optional<AgentApprovalEntity> findByTenantIdAndId(UUID tenantId, UUID id);
    long countByTenantIdAndStatus(UUID tenantId, ApprovalStatus status);
}
