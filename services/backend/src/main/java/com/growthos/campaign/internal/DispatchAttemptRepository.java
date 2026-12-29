package com.growthos.campaign.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface DispatchAttemptRepository extends JpaRepository<DispatchAttemptEntity, UUID> {
    List<DispatchAttemptEntity> findByTenantIdAndJobIdOrderByAttemptNumberAsc(UUID tenantId, UUID jobId);
}
