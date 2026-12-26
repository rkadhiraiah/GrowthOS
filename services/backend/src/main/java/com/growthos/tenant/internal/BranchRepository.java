package com.growthos.tenant.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface BranchRepository extends JpaRepository<BranchEntity, UUID> {

    List<BranchEntity> findByTenantIdOrderByCreatedAtAsc(UUID tenantId);

    boolean existsByTenantIdAndCode(UUID tenantId, String code);

    long countByTenantId(UUID tenantId);
}
