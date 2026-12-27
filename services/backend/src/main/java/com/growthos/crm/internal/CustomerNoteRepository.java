package com.growthos.crm.internal;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

interface CustomerNoteRepository extends JpaRepository<CustomerNoteEntity, UUID> {

    Optional<CustomerNoteEntity> findByTenantIdAndCustomerIdAndId(UUID tenantId, UUID customerId, UUID id);

    Page<CustomerNoteEntity> findByTenantIdAndCustomerIdAndArchivedAtIsNullOrderByCreatedAtDesc(
            UUID tenantId, UUID customerId, Pageable pageable
    );

    Page<CustomerNoteEntity> findByTenantIdAndCustomerIdOrderByCreatedAtDesc(
            UUID tenantId, UUID customerId, Pageable pageable
    );
}
