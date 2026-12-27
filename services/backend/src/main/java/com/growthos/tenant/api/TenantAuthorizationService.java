package com.growthos.tenant.api;

import java.util.List;
import java.util.UUID;

/**
 * Public tenant authorization contract exposed to business modules (CRM, Messaging, Booking).
 * Enforces server-side membership validation and records denials via the audit service (NFR-001).
 */
public interface TenantAuthorizationService {

    MemberAccess requireActiveMember(UUID userId, UUID tenantId);

    MemberAccess requireManager(UUID userId, UUID tenantId);

    void requireActiveAssignee(UUID tenantId, UUID actorUserId, UUID assigneeUserId);

    List<MemberAccess> listActiveMembers(UUID tenantId);

    record MemberAccess(
            UUID userId,
            UUID tenantId,
            String roleCode,
            boolean owner,
            boolean manager,
            boolean canWriteCrm
    ) {
    }
}
