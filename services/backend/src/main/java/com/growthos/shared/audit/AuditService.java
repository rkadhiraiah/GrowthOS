package com.growthos.shared.audit;

import java.util.Map;
import java.util.UUID;

public interface AuditService {

    /**
     * Records an audit event within the caller's transaction (commits atomically with business mutations).
     */
    void record(
            UUID tenantId,
            String actorType,
            String actorId,
            String action,
            String resourceType,
            String resourceId,
            Map<String, Object> metadata
    );

    /**
     * Records a security event in an independent transaction so failed logins and access denials
     * persist even if the enclosing operation throws or rolls back.
     */
    void recordSecurityEvent(
            UUID tenantId,
            String actorType,
            String actorId,
            String action,
            String resourceType,
            String resourceId,
            Map<String, Object> metadata
    );
}
