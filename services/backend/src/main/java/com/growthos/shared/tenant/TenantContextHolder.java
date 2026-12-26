package com.growthos.shared.tenant;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Server-side tenant context holder. Populated exclusively from verified
 * authentication tokens or verified webhook channel mappings (NFR-001).
 */
public final class TenantContextHolder {

    private static final ThreadLocal<UUID> CURRENT_TENANT = new ThreadLocal<>();

    private TenantContextHolder() {
    }

    public static void setTenantId(UUID tenantId) {
        CURRENT_TENANT.set(Objects.requireNonNull(tenantId, "tenantId must not be null"));
    }

    public static Optional<UUID> getTenantId() {
        return Optional.ofNullable(CURRENT_TENANT.get());
    }

    public static UUID requireTenantId() {
        UUID tenantId = CURRENT_TENANT.get();
        if (tenantId == null) {
            throw new IllegalStateException("No authenticated tenant context available.");
        }
        return tenantId;
    }

    public static void clear() {
        CURRENT_TENANT.remove();
    }
}
