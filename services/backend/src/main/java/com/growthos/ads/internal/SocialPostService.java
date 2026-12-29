package com.growthos.ads.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Organic social publishing foundation kept strictly separate from paid advertising spend (S9-12).
 */
@Service
public class SocialPostService {

    private static final Set<String> PLATFORMS = Set.of("INSTAGRAM", "FACEBOOK");

    private final SocialPostDraftRepository repository;
    private final TenantAuthorizationService tenantAuth;
    private final AdAuditService auditService;

    SocialPostService(SocialPostDraftRepository repository, TenantAuthorizationService tenantAuth, AdAuditService auditService) {
        this.repository = repository;
        this.tenantAuth = tenantAuth;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<AdsDtos.SocialPostResponse> list(AuthenticatedUser actor, UUID tenantId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        return repository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(p -> new AdsDtos.SocialPostResponse(
                        p.getId(), p.getPlatform(), p.getCaption(), p.getMediaUrl(),
                        p.getStatus(), p.getScheduledAt(), p.getCreatedAt()
                )).toList();
    }

    @Transactional
    public AdsDtos.SocialPostResponse createDraft(
            AuthenticatedUser actor, UUID tenantId, String platform, String caption, String mediaUrl, Instant scheduledAt
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        String p = platform == null ? "" : platform.trim().toUpperCase(Locale.ROOT);
        if (!PLATFORMS.contains(p)) {
            throw new IllegalArgumentException("Unsupported social platform: " + platform);
        }
        SocialPostDraftEntity saved = repository.save(new SocialPostDraftEntity(
                UUID.randomUUID(), tenantId, p, caption.trim(),
                (mediaUrl == null || mediaUrl.isBlank()) ? null : mediaUrl.trim(),
                scheduledAt, actor.userId(), Instant.now()
        ));
        auditService.record(tenantId, actor.userId().toString(), "SOCIAL_POST_DRAFT_CREATED",
                "SOCIAL_POST_DRAFT", saved.getId().toString(), Map.of("platform", p));
        return new AdsDtos.SocialPostResponse(
                saved.getId(), saved.getPlatform(), saved.getCaption(), saved.getMediaUrl(),
                saved.getStatus(), saved.getScheduledAt(), saved.getCreatedAt()
        );
    }
}
