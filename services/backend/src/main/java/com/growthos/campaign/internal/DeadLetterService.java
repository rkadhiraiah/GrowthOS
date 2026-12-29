package com.growthos.campaign.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.shared.audit.AuditService;
import com.growthos.shared.web.ResourceNotFoundException;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class DeadLetterService {

    private final DeadLetterJobRepository deadLetterRepository;
    private final TenantAuthorizationService tenantAuth;
    private final AuditService auditService;

    DeadLetterService(
            DeadLetterJobRepository deadLetterRepository,
            TenantAuthorizationService tenantAuth,
            AuditService auditService
    ) {
        this.deadLetterRepository = deadLetterRepository;
        this.tenantAuth = tenantAuth;
        this.auditService = auditService;
    }

    @Transactional
    void record(DispatchJobEntity job, String reasonCode, String errorSummary, Instant now) {
        if (deadLetterRepository.findByTenantIdAndJobId(job.getTenantId(), job.getId()).isPresent()) {
            return;
        }
        deadLetterRepository.save(new DeadLetterJobEntity(
                UUID.randomUUID(), job.getTenantId(), job.getCampaignId(), job.getId(), job.getRecipientId(),
                reasonCode, errorSummary, job.getAttemptCount(), now
        ));
    }

    @Transactional(readOnly = true)
    public List<BroadcastDtos.DeadLetterResponse> list(AuthenticatedUser actor, UUID tenantId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        return deadLetterRepository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(this::toResponse).toList();
    }

    @Transactional
    public BroadcastDtos.DeadLetterResponse resolve(AuthenticatedUser actor, UUID tenantId, UUID id, String note) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        DeadLetterJobEntity entity = deadLetterRepository.findByTenantIdAndId(tenantId, id)
                .orElseThrow(() -> new ResourceNotFoundException("Dead-letter job not found."));
        entity.resolve(actor.userId(), note, Instant.now());
        deadLetterRepository.save(entity);
        auditService.record(tenantId, "USER", actor.userId().toString(), "DEAD_LETTER_RESOLVED",
                "DEAD_LETTER_JOB", id.toString(), Map.of("jobId", entity.getJobId().toString()));
        return toResponse(entity);
    }

    private BroadcastDtos.DeadLetterResponse toResponse(DeadLetterJobEntity d) {
        return new BroadcastDtos.DeadLetterResponse(
                d.getId(), d.getCampaignId(), d.getJobId(), d.getRecipientId(),
                d.getReasonCode(), d.getErrorSummary(), d.getAttemptCount(),
                d.isResolved(), d.getResolutionNote(), d.getCreatedAt(), d.getResolvedAt()
        );
    }
}
