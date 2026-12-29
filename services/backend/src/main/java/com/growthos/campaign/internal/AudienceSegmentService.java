package com.growthos.campaign.internal;

import com.growthos.crm.api.CrmAudiencePort;
import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.shared.audit.AuditService;
import com.growthos.shared.web.ResourceNotFoundException;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class AudienceSegmentService {

    private static final Set<String> ALLOWED_FILTER_KEYS = Set.of(
            "customerStatus", "customerSource", "leadStatus", "leadSource",
            "consentStatus", "createdAfter", "createdBefore"
    );

    private final AudienceSegmentRepository segmentRepository;
    private final CrmAudiencePort crmAudiencePort;
    private final ConsentEligibilityService eligibilityService;
    private final TenantAuthorizationService tenantAuth;
    private final AuditService auditService;

    AudienceSegmentService(
            AudienceSegmentRepository segmentRepository,
            CrmAudiencePort crmAudiencePort,
            ConsentEligibilityService eligibilityService,
            TenantAuthorizationService tenantAuth,
            AuditService auditService
    ) {
        this.segmentRepository = segmentRepository;
        this.crmAudiencePort = crmAudiencePort;
        this.eligibilityService = eligibilityService;
        this.tenantAuth = tenantAuth;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<BroadcastDtos.SegmentResponse> listSegments(AuthenticatedUser actor, UUID tenantId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        return segmentRepository.findByTenantIdAndArchivedAtIsNullOrderByCreatedAtDesc(tenantId).stream()
                .map(this::toResponse).toList();
    }

    @Transactional
    public BroadcastDtos.SegmentResponse createSegment(
            AuthenticatedUser actor, UUID tenantId, String name, String description, Map<String, Object> filters
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        Map<String, Object> validated = validateFilters(filters);
        AudienceSegmentEntity entity = segmentRepository.save(new AudienceSegmentEntity(
                UUID.randomUUID(), tenantId, name.trim(),
                (description == null || description.isBlank()) ? null : description.trim(),
                validated, actor.userId(), Instant.now()
        ));
        auditService.record(tenantId, "USER", actor.userId().toString(), "AUDIENCE_SEGMENT_CREATED",
                "AUDIENCE_SEGMENT", entity.getId().toString(), Map.of("name", entity.getName()));
        return toResponse(entity);
    }

    @Transactional(readOnly = true)
    public BroadcastDtos.AudiencePreviewResponse previewSegment(AuthenticatedUser actor, UUID tenantId, UUID segmentId, long unitCostMinor, String currency) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        ConsentEligibilityService.EligibilityReport report = resolveEligibility(tenantId, segmentId);
        long estCost = (long) report.eligible().size() * Math.max(0L, unitCostMinor);
        return new BroadcastDtos.AudiencePreviewResponse(
                report.allRows().size(),
                report.eligible().size(),
                report.excludedNoConsent(),
                report.excludedNoPhone(),
                report.excludedArchived(),
                estCost,
                currency,
                report.allRows().stream().limit(50).toList()
        );
    }

    ConsentEligibilityService.EligibilityReport resolveEligibility(UUID tenantId, UUID segmentId) {
        Map<String, Object> filters = Map.of();
        if (segmentId != null) {
            AudienceSegmentEntity seg = segmentRepository.findByTenantIdAndId(tenantId, segmentId)
                    .orElseThrow(() -> new ResourceNotFoundException("Audience segment not found in this business."));
            filters = seg.getFiltersJson();
        }
        CrmAudiencePort.SegmentFilter sf = new CrmAudiencePort.SegmentFilter(
                str(filters, "customerStatus"),
                str(filters, "customerSource"),
                str(filters, "leadStatus"),
                str(filters, "leadSource"),
                parseInstant(filters, "createdAfter"),
                parseInstant(filters, "createdBefore")
        );
        List<CrmAudiencePort.AudienceCandidate> candidates = crmAudiencePort.findCandidates(tenantId, sf);
        return eligibilityService.evaluate(tenantId, candidates);
    }

    private Map<String, Object> validateFilters(Map<String, Object> raw) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (raw == null) return out;
        for (Map.Entry<String, Object> e : raw.entrySet()) {
            if (!ALLOWED_FILTER_KEYS.contains(e.getKey())) {
                throw new IllegalArgumentException("Unsupported segment filter key: " + e.getKey());
            }
            if (e.getValue() != null && !String.valueOf(e.getValue()).isBlank()) {
                out.put(e.getKey(), String.valueOf(e.getValue()).trim());
            }
        }
        return out;
    }

    private String str(Map<String, Object> m, String k) {
        Object v = m.get(k);
        return v == null ? null : String.valueOf(v);
    }

    private Instant parseInstant(Map<String, Object> m, String k) {
        String s = str(m, k);
        if (s == null || s.isBlank()) return null;
        return Instant.parse(s);
    }

    private BroadcastDtos.SegmentResponse toResponse(AudienceSegmentEntity s) {
        return new BroadcastDtos.SegmentResponse(s.getId(), s.getName(), s.getDescription(), s.getFiltersJson(), s.getCreatedAt());
    }
}
