package com.growthos.automation.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface WorkflowDefinitionRepository extends JpaRepository<WorkflowDefinitionEntity, UUID> {
    List<WorkflowDefinitionEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
    List<WorkflowDefinitionEntity> findByTenantIdAndTriggerEventAndEnabledTrue(UUID tenantId, String triggerEvent);
    Optional<WorkflowDefinitionEntity> findByTenantIdAndId(UUID tenantId, UUID id);
}
