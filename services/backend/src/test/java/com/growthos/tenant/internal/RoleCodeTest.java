package com.growthos.tenant.internal;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RoleCodeTest {

    @Test
    void ownerCanAssignAndModifyAllRoles() {
        for (RoleCode role : RoleCode.values()) {
            assertThat(RoleCode.BUSINESS_OWNER.canAssign(role)).isTrue();
            assertThat(RoleCode.BUSINESS_OWNER.canModify(role)).isTrue();
        }
    }

    @Test
    void adminCannotAssignOrModifyOwnerOrAdmin() {
        assertThat(RoleCode.BUSINESS_ADMIN.canAssign(RoleCode.BUSINESS_OWNER)).isFalse();
        assertThat(RoleCode.BUSINESS_ADMIN.canAssign(RoleCode.BUSINESS_ADMIN)).isFalse();
        assertThat(RoleCode.BUSINESS_ADMIN.canModify(RoleCode.BUSINESS_OWNER)).isFalse();
        assertThat(RoleCode.BUSINESS_ADMIN.canModify(RoleCode.BUSINESS_ADMIN)).isFalse();

        assertThat(RoleCode.BUSINESS_ADMIN.canAssign(RoleCode.BRANCH_MANAGER)).isTrue();
        assertThat(RoleCode.BUSINESS_ADMIN.canAssign(RoleCode.MARKETING_MANAGER)).isTrue();
        assertThat(RoleCode.BUSINESS_ADMIN.canAssign(RoleCode.SALES_AGENT)).isTrue();
        assertThat(RoleCode.BUSINESS_ADMIN.canAssign(RoleCode.SUPPORT_AGENT)).isTrue();
    }

    @Test
    void nonManagerRolesCannotManageMemberships() {
        for (RoleCode role : new RoleCode[]{RoleCode.BRANCH_MANAGER, RoleCode.MARKETING_MANAGER, RoleCode.SALES_AGENT, RoleCode.SUPPORT_AGENT}) {
            assertThat(role.isManager()).isFalse();
            assertThat(role.canAssign(RoleCode.SUPPORT_AGENT)).isFalse();
            assertThat(role.canModify(RoleCode.SUPPORT_AGENT)).isFalse();
        }
    }
}
