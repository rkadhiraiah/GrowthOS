package com.growthos.tenant.internal;

import java.util.Set;

enum RoleCode {
    BUSINESS_OWNER,
    BUSINESS_ADMIN,
    BRANCH_MANAGER,
    MARKETING_MANAGER,
    SALES_AGENT,
    SUPPORT_AGENT;

    private static final Set<RoleCode> ADMIN_ASSIGNABLE = Set.of(
            BRANCH_MANAGER, MARKETING_MANAGER, SALES_AGENT, SUPPORT_AGENT
    );

    boolean isOwner() {
        return this == BUSINESS_OWNER;
    }

    boolean isManager() {
        return this == BUSINESS_OWNER || this == BUSINESS_ADMIN;
    }

    boolean canAssign(RoleCode targetRole) {
        if (this == BUSINESS_OWNER) {
            return true;
        }
        if (this == BUSINESS_ADMIN) {
            return ADMIN_ASSIGNABLE.contains(targetRole);
        }
        return false;
    }

    boolean canModify(RoleCode existingRole) {
        if (this == BUSINESS_OWNER) {
            return true;
        }
        if (this == BUSINESS_ADMIN) {
            return ADMIN_ASSIGNABLE.contains(existingRole);
        }
        return false;
    }
}
