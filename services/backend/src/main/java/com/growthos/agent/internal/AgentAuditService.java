package com.growthos.agent.internal;

import com.growthos.shared.audit.AuditService;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;

@Service
public class AgentAuditService {

    private final AuditService auditService;

    AgentAuditService(AuditService auditService) {
        this.auditService = auditService;
    }

    void record(UUID tenantId, String actorType, String actorId, String action, String resourceType, String resourceId, Map<String, Object> metadata) {
        auditService.record(tenantId, actorType, actorId, action, resourceType, resourceId, AgentJsonUtil.redactMap(metadata));
    }

    void recordSecurity(UUID tenantId, String actorType, String actorId, String action, String resourceType, String resourceId, Map<String, Object> metadata) {
        auditService.recordSecurityEvent(tenantId, actorType, actorId, action, resourceType, resourceId, AgentJsonUtil.redactMap(metadata));
    }
}
