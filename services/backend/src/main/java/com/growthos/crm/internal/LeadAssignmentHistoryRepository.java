package com.growthos.crm.internal;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

interface LeadAssignmentHistoryRepository extends JpaRepository<LeadAssignmentHistoryEntity, UUID> {

    Page<LeadAssignmentHistoryEntity> findByTenantIdAndLeadIdOrderByCreatedAtDesc(UUID tenantId, UUID leadId, Pageable pageable);
}
