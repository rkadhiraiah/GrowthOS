package com.growthos.analytics.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class AnalyticsAuthorizationService {

    private final TenantAuthorizationService tenantAuth;

    AnalyticsAuthorizationService(TenantAuthorizationService tenantAuth) {
        this.tenantAuth = tenantAuth;
    }

    TenantAuthorizationService.MemberAccess requireViewer(AuthenticatedUser actor, UUID tenantId) {
        return tenantAuth.requireActiveMember(actor.userId(), tenantId);
    }

    TenantAuthorizationService.MemberAccess requireManager(AuthenticatedUser actor, UUID tenantId) {
        return tenantAuth.requireManager(actor.userId(), tenantId);
    }

    boolean canViewDashboard(TenantAuthorizationService.MemberAccess member, DashboardEntity dashboard) {
        if (member.owner() || dashboard.getOwnerUserId().equals(member.userId())) {
            return true;
        }
        return switch (dashboard.getVisibility()) {
            case "TENANT_SHARED" -> true;
            case "ROLE_BASED" -> {
                List<String> roles = dashboard.getAllowedRolesJson();
                yield roles == null || roles.isEmpty() || roles.contains(member.roleCode());
            }
            default -> false;
        };
    }

    boolean canViewWidget(TenantAuthorizationService.MemberAccess member, DashboardWidgetEntity widget) {
        if (member.owner()) {
            return true;
        }
        List<String> roles = widget.getAllowedRolesJson();
        return roles == null || roles.isEmpty() || roles.contains(member.roleCode());
    }
}
