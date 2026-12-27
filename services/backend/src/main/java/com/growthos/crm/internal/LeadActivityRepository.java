package com.growthos.crm.internal;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

interface LeadActivityRepository extends JpaRepository<LeadActivityEntity, UUID> {

    Page<LeadActivityEntity> findByTenantIdAndLeadIdOrderByCreatedAtDesc(UUID tenantId, UUID leadId, Pageable pageable);
}
