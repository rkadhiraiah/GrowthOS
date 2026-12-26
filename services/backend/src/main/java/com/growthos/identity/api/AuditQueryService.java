package com.growthos.identity.api;

import java.util.List;
import java.util.UUID;

/**
 * Immutable summary of an audit log entry exposed across module boundaries.
 */
public interface AuditQueryService {

    List<AuditRecordView> findRecentByTenant(UUID tenantId, int limit);

    record AuditRecordView(
            UUID id,
            String actorType,
            String actorId,
            String action,
            String resourceType,
            String resourceId,
            java.util.Map<String, Object> metadata,
            java.time.Instant createdAt
    ) {
    }
}
