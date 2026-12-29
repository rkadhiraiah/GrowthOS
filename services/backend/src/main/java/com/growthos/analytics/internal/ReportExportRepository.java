package com.growthos.analytics.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface ReportExportRepository extends JpaRepository<ReportExportEntity, UUID> {
    List<ReportExportEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
    Optional<ReportExportEntity> findByTenantIdAndId(UUID tenantId, UUID id);
}
