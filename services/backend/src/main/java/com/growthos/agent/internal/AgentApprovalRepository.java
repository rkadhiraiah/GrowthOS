package com.growthos.agent.internal;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface AgentApprovalRepository extends JpaRepository<AgentApprovalEntity, UUID> {
    List<AgentApprovalEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
    List<AgentApprovalEntity> findByTenantIdAndStatusOrderByExpiresAtAsc(UUID tenantId, ApprovalStatus status);
    Optional<AgentApprovalEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM AgentApprovalEntity a WHERE a.tenantId = :tenantId AND a.id = :id")
    Optional<AgentApprovalEntity> findByTenantIdAndIdForUpdate(@Param("tenantId") UUID tenantId, @Param("id") UUID id);

    long countByTenantIdAndStatus(UUID tenantId, ApprovalStatus status);
}
