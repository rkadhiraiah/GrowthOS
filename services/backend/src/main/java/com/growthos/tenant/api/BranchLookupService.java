package com.growthos.tenant.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Read-only branch metadata contract exposed to business modules (Booking, Analytics)
 * via Spring Modulith NamedInterface("api").
 */
public interface BranchLookupService {

    Optional<BranchInfo> findBranch(UUID tenantId, UUID branchId);

    List<BranchInfo> listBranches(UUID tenantId);

    record BranchInfo(
            UUID id,
            UUID tenantId,
            String name,
            String code,
            String timezone,
            boolean active
    ) {
    }
}
