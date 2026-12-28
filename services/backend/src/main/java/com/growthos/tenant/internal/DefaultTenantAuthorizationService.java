package com.growthos.tenant.internal;

import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
class DefaultTenantAuthorizationService implements TenantAuthorizationService {

    private final TenantAccessService accessService;
    private final MembershipRepository membershipRepository;

    DefaultTenantAuthorizationService(TenantAccessService accessService, MembershipRepository membershipRepository) {
        this.accessService = accessService;
        this.membershipRepository = membershipRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public MemberAccess requireActiveMember(UUID userId, UUID tenantId) {
        return toAccess(accessService.requireActiveMembership(userId, tenantId));
    }

    @Override
    @Transactional(readOnly = true)
    public MemberAccess requireManager(UUID userId, UUID tenantId) {
        return toAccess(accessService.requireManager(userId, tenantId));
    }

    @Override
    @Transactional(readOnly = true)
    public void requireActiveAssignee(UUID tenantId, UUID actorUserId, UUID assigneeUserId) {
        boolean active = membershipRepository.findByTenantIdAndUserIdAndStatus(tenantId, assigneeUserId, "ACTIVE").isPresent();
        if (!active) {
            accessService.recordSecurityDenial(
                    tenantId,
                    actorUserId,
                    "INVALID_ASSIGNEE_DENIED",
                    Map.of("targetAssigneeId", assigneeUserId.toString(), "reason", "not_active_tenant_member")
            );
            throw new AccessDeniedException("Assignee must be an active member of this business.");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<MemberAccess> listActiveMembers(UUID tenantId) {
        return membershipRepository.findByTenantIdOrderByCreatedAtAsc(tenantId).stream()
                .filter(m -> "ACTIVE".equals(m.getStatus()))
                .map(this::toAccess)
                .toList();
    }

    private MemberAccess toAccess(MembershipEntity m) {
        RoleCode role = m.getRoleCode();
        boolean canWriteCrm = role != RoleCode.SUPPORT_AGENT;
        return new MemberAccess(
                m.getUserId(),
                m.getTenantId(),
                role.name(),
                role.isOwner(),
                role.isManager(),
                canWriteCrm
        );
    }
}
