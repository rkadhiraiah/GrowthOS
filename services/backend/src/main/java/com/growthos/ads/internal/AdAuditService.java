package com.growthos.ads.internal;

import com.growthos.shared.audit.AuditService;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;

@Service
public class AdAuditService {

    private final AuditService auditService;

    AdAuditService(AuditService auditService) {
        this.auditService = auditService;
    }

    void record(UUID tenantId, String actorId, String action, String resourceType, String resourceId, Map<String, Object> meta) {
        auditService.record(tenantId, "USER", actorId, action, resourceType, resourceId, meta);
    }

    void recordSystem(UUID tenantId, String action, String resourceType, String resourceId, Map<String, Object> meta) {
        auditService.record(tenantId, "SYSTEM", "ads-engine", action, resourceType, resourceId, meta);
    }

    void recordSecurity(UUID tenantId, String actorId, String action, String resourceType, String resourceId, Map<String, Object> meta) {
        auditService.recordSecurityEvent(tenantId, "USER", actorId, action, resourceType, resourceId, meta);
    }
}
