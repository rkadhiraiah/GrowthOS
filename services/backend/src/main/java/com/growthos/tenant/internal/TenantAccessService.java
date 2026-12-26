package com.growthos.tenant.internal;

import com.growthos.shared.audit.AuditService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
class TenantAccessService {

    private final MembershipRepository membershipRepository;
    private final TenantRepository tenantRepository;
    private final AuditService auditService;

    TenantAccessService(
            MembershipRepository membershipRepository,
            TenantRepository tenantRepository,
            AuditService auditService
    ) {
        this.membershipRepository = membershipRepository;
        this.tenantRepository = tenantRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    MembershipEntity requireActiveMembership(UUID userId, UUID tenantId) {
        return membershipRepository.findByTenantIdAndUserIdAndStatus(tenantId, userId, "ACTIVE")
                .orElseThrow(() -> {
                    recordSecurityDenial(tenantId, userId, "CROSS_TENANT_ACCESS_DENIED", Map.of("requestedTenantId", tenantId.toString()));
                    return new AccessDeniedException("You do not have access to this business.");
                });
    }

    @Transactional(readOnly = true)
    MembershipEntity requireManager(UUID userId, UUID tenantId) {
        MembershipEntity membership = requireActiveMembership(userId, tenantId);
        if (!membership.getRoleCode().isManager()) {
            recordSecurityDenial(tenantId, userId, "INSUFFICIENT_ROLE_DENIED", Map.of("role", membership.getRoleCode().name()));
            throw new AccessDeniedException("Manager privileges are required for this action.");
        }
        return membership;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    void recordSecurityDenial(UUID tenantId, UUID userId, String action, Map<String, Object> metadata) {
        UUID safeTenantId = (tenantId != null && tenantRepository.existsById(tenantId)) ? tenantId : null;
        auditService.recordSecurityEvent(
                safeTenantId,
                "USER",
                userId.toString(),
                action,
                "TENANT",
                tenantId == null ? null : tenantId.toString(),
                metadata
        );
    }
}
