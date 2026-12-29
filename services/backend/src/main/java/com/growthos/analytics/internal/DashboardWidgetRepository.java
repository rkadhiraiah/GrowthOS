package com.growthos.analytics.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface DashboardWidgetRepository extends JpaRepository<DashboardWidgetEntity, UUID> {
    List<DashboardWidgetEntity> findByTenantIdAndDashboardIdOrderByPositionOrderAsc(UUID tenantId, UUID dashboardId);
    Optional<DashboardWidgetEntity> findByTenantIdAndDashboardIdAndId(UUID tenantId, UUID dashboardId, UUID id);
}
