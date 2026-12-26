package com.growthos.shared.tenant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TenantContextHolderTest {

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void setsAndClearsTenantContextSafely() {
        UUID tenantId = UUID.randomUUID();
        TenantContextHolder.setTenantId(tenantId);

        assertThat(TenantContextHolder.getTenantId()).contains(tenantId);
        assertThat(TenantContextHolder.requireTenantId()).isEqualTo(tenantId);

        TenantContextHolder.clear();
        assertThat(TenantContextHolder.getTenantId()).isEmpty();
    }

    @Test
    void rejectsNullTenantId() {
        assertThatThrownBy(() -> TenantContextHolder.setTenantId(null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void requireThrowsWhenTenantMissing() {
        assertThatThrownBy(TenantContextHolder::requireTenantId)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("tenant context");
    }
}
