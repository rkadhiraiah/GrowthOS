package com.growthos.automation.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface WorkflowStepRepository extends JpaRepository<WorkflowStepEntity, UUID> {
    List<WorkflowStepEntity> findByTenantIdAndExecutionIdOrderByStepIndexAsc(UUID tenantId, UUID executionId);
}
