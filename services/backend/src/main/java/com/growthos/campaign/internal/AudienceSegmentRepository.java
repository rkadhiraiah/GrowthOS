package com.growthos.campaign.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface AudienceSegmentRepository extends JpaRepository<AudienceSegmentEntity, UUID> {
    List<AudienceSegmentEntity> findByTenantIdAndArchivedAtIsNullOrderByCreatedAtDesc(UUID tenantId);
    Optional<AudienceSegmentEntity> findByTenantIdAndId(UUID tenantId, UUID id);
}
