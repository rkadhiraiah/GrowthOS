package com.growthos.crm.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Read-only CRM audience segmentation port exposed to Campaign Engine via NamedInterface("api").
 * Supports structured validated filters only (zero arbitrary user SQL).
 */
public interface CrmAudiencePort {

    List<AudienceCandidate> findCandidates(UUID tenantId, SegmentFilter filter);

    record SegmentFilter(
            String customerStatus,
            String customerSource,
            String leadStatus,
            String leadSource,
            Instant createdAfter,
            Instant createdBefore
    ) {}

    record AudienceCandidate(
            UUID customerId,
            String fullName,
            String phone,
            String status,
            String source,
            Instant createdAt
    ) {}
}
