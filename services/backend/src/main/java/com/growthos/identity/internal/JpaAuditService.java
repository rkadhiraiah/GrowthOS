package com.growthos.identity.internal;

import com.growthos.identity.api.AuditQueryService;
import com.growthos.shared.audit.AuditService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
class JpaAuditService implements AuditService, AuditQueryService {

    private final AuditLogRepository repository;

    JpaAuditService(AuditLogRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public void record(
            UUID tenantId,
            String actorType,
            String actorId,
            String action,
            String resourceType,
            String resourceId,
            Map<String, Object> metadata
    ) {
        persist(tenantId, actorType, actorId, action, resourceType, resourceId, metadata);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSecurityEvent(
            UUID tenantId,
            String actorType,
            String actorId,
            String action,
            String resourceType,
            String resourceId,
            Map<String, Object> metadata
    ) {
        persist(tenantId, actorType, actorId, action, resourceType, resourceId, metadata);
    }

    private void persist(
            UUID tenantId,
            String actorType,
            String actorId,
            String action,
            String resourceType,
            String resourceId,
            Map<String, Object> metadata
    ) {
        AuditLogEntity entity = new AuditLogEntity(
                UUID.randomUUID(),
                tenantId,
                actorType,
                actorId,
                action,
                resourceType,
                resourceId,
                metadata == null ? Map.of() : metadata,
                Instant.now()
        );
        repository.save(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AuditRecordView> findRecentByTenant(UUID tenantId, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 100));
        return repository.findByTenantIdOrderByCreatedAtDesc(tenantId, PageRequest.of(0, safeLimit))
                .stream()
                .map(e -> new AuditRecordView(
                        e.getId(),
                        e.getActorType(),
                        e.getActorId(),
                        e.getAction(),
                        e.getResourceType(),
                        e.getResourceId(),
                        e.getMetadata(),
                        e.getCreatedAt()
                ))
                .toList();
    }
}
