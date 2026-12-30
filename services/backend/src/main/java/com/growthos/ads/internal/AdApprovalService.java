package com.growthos.ads.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.shared.web.ConflictException;
import com.growthos.shared.web.ResourceNotFoundException;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class AdApprovalService {

    private static final Duration APPROVAL_TTL = Duration.ofHours(24);

    private final AdCampaignRepository campaignRepository;
    private final AdAccountRepository accountRepository;
    private final AdApprovalRepository approvalRepository;
    private final TenantAuthorizationService tenantAuth;
    private final AdAuditService auditService;

    AdApprovalService(
            AdCampaignRepository campaignRepository,
            AdAccountRepository accountRepository,
            AdApprovalRepository approvalRepository,
            TenantAuthorizationService tenantAuth,
            AdAuditService auditService
    ) {
        this.campaignRepository = campaignRepository;
        this.accountRepository = accountRepository;
        this.approvalRepository = approvalRepository;
        this.tenantAuth = tenantAuth;
        this.auditService = auditService;
    }

    @Transactional
    public AdsDtos.ApprovalResponse submitForApproval(AuthenticatedUser actor, UUID tenantId, UUID campaignId, String actionType) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        AdCampaignEntity c = campaignRepository.findByTenantIdAndId(tenantId, campaignId)
                .orElseThrow(() -> new ResourceNotFoundException("Ad campaign not found."));
        AdAccountEntity account = accountRepository.findByTenantIdAndId(tenantId, c.getAdAccountId())
                .orElseThrow(() -> new ResourceNotFoundException("Ad account not found."));

        if ("DAILY".equals(c.getBudgetType()) && c.getBudgetMinor() > account.getDailySpendCapMinor()) {
            throw new ConflictException("Campaign daily budget (" + c.getBudgetMinor() + ") exceeds account spend cap (" + account.getDailySpendCapMinor() + ").");
        }
        if (!List.of("DRAFT", "REJECTED", "PAUSED").contains(c.getStatus())) {
            throw new ConflictException("Only DRAFT, REJECTED, or PAUSED campaigns can be submitted for approval.");
        }

        Instant now = Instant.now();
        invalidateOpenApprovals(tenantId, campaignId, now);

        String resolvedAction = (actionType == null || actionType.isBlank()) ? "ACTIVATE_CAMPAIGN" : actionType.trim();
        Map<String, Object> snapshot = buildSnapshot(c, account);
        String hash = AdCanonicalHasher.sha256(snapshot);

        AdApprovalEntity saved = approvalRepository.save(new AdApprovalEntity(
                UUID.randomUUID(), tenantId, campaignId, resolvedAction,
                snapshot, hash, actor.userId(), now.plus(APPROVAL_TTL), now
        ));
        c.submitForApproval(now);
        campaignRepository.save(c);

        auditService.record(tenantId, actor.userId().toString(), "AD_CAMPAIGN_SUBMITTED",
                "AD_CAMPAIGN", campaignId.toString(),
                Map.of("approvalId", saved.getId().toString(), "actionType", resolvedAction, "snapshotSha256", hash));
        return toResponse(saved);
    }

    @Transactional
    public AdsDtos.ApprovalResponse decide(
            AuthenticatedUser actor, UUID tenantId, UUID campaignId, UUID approvalId,
            boolean approve, String note
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        AdCampaignEntity c = campaignRepository.findByTenantIdAndId(tenantId, campaignId)
                .orElseThrow(() -> new ResourceNotFoundException("Ad campaign not found."));
        AdAccountEntity account = accountRepository.findByTenantIdAndId(tenantId, c.getAdAccountId())
                .orElseThrow(() -> new ResourceNotFoundException("Ad account not found."));
        AdApprovalEntity approval = approvalRepository.findByTenantIdAndIdForUpdate(tenantId, approvalId)
                .filter(a -> a.getCampaignId().equals(campaignId))
                .orElseThrow(() -> new ResourceNotFoundException("Ad approval not found."));

        Instant now = Instant.now();
        if (!"PENDING".equals(approval.getStatus())) {
            auditService.recordSecurity(tenantId, actor.userId().toString(),
                    "AD_APPROVAL_REPLAY_BLOCKED", "AD_APPROVAL", approvalId.toString(),
                    Map.of("status", approval.getStatus()));
            throw new ConflictException("Approval decision already finalized: " + approval.getStatus());
        }
        if (approval.getExpiresAt().isBefore(now)) {
            approval.expire();
            approvalRepository.save(approval);
            c.markRejected(now);
            campaignRepository.save(c);
            throw new ConflictException("Approval request has expired.");
        }

        if (approve) {
            String currentHash = AdCanonicalHasher.sha256(buildSnapshot(c, account));
            if (!currentHash.equals(approval.getSnapshotSha256().trim())) {
                approval.invalidate(now);
                approvalRepository.save(approval);
                auditService.recordSecurity(tenantId, actor.userId().toString(),
                        "AD_APPROVAL_HASH_MISMATCH", "AD_APPROVAL", approvalId.toString(),
                        Map.of("expected", approval.getSnapshotSha256().trim(), "actual", currentHash));
                throw new ConflictException("Campaign parameters changed after submission; approval invalidated.");
            }
            approval.approve(actor.userId(), note, now);
            c.markApproved(currentHash, now);
            auditService.record(tenantId, actor.userId().toString(), "AD_CAMPAIGN_APPROVED",
                    "AD_CAMPAIGN", campaignId.toString(),
                    Map.of("approvalId", approvalId.toString(), "snapshotSha256", currentHash));
        } else {
            approval.reject(actor.userId(), note, now);
            c.markRejected(now);
            auditService.record(tenantId, actor.userId().toString(), "AD_CAMPAIGN_REJECTED",
                    "AD_CAMPAIGN", campaignId.toString(), Map.of("approvalId", approvalId.toString()));
        }

        approvalRepository.save(approval);
        campaignRepository.save(c);
        return toResponse(approval);
    }

    @Transactional
    void invalidateOpenApprovals(UUID tenantId, UUID campaignId, Instant now) {
        for (AdApprovalEntity existing : approvalRepository.findByTenantIdAndCampaignIdOrderByCreatedAtDesc(tenantId, campaignId)) {
            if ("PENDING".equals(existing.getStatus()) || "APPROVED".equals(existing.getStatus())) {
                existing.invalidate(now);
                approvalRepository.save(existing);
            }
        }
    }

    @Transactional(readOnly = true)
    public List<AdsDtos.ApprovalResponse> listForTenant(AuthenticatedUser actor, UUID tenantId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        return approvalRepository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(this::toResponse).toList();
    }

    Map<String, Object> buildSnapshot(AdCampaignEntity c, AdAccountEntity a) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("campaignId", c.getId().toString());
        snap.put("adAccountId", a.getId().toString());
        snap.put("providerAccountId", a.getProviderAccountId());
        snap.put("name", c.getName());
        snap.put("objective", c.getObjective());
        snap.put("budgetType", c.getBudgetType());
        snap.put("budgetMinor", c.getBudgetMinor());
        snap.put("currency", c.getCurrency().trim());
        snap.put("audience", c.getAudienceJson() == null ? Map.of() : c.getAudienceJson());
        snap.put("placements", c.getPlacementsJson() == null ? List.of() : c.getPlacementsJson());
        snap.put("creativeHeadline", c.getCreativeHeadline() == null ? "" : c.getCreativeHeadline());
        snap.put("creativeBody", c.getCreativeBody() == null ? "" : c.getCreativeBody());
        snap.put("creativeCta", c.getCreativeCta() == null ? "" : c.getCreativeCta());
        snap.put("destinationUrl", c.getDestinationUrl() == null ? "" : c.getDestinationUrl());
        snap.put("startAt", c.getStartAt() == null ? "" : c.getStartAt().toString());
        snap.put("endAt", c.getEndAt() == null ? "" : c.getEndAt().toString());
        return snap;
    }

    private AdsDtos.ApprovalResponse toResponse(AdApprovalEntity a) {
        return new AdsDtos.ApprovalResponse(
                a.getId(), a.getCampaignId(), a.getActionType(), a.getSnapshotJson(),
                a.getSnapshotSha256().trim(), a.getStatus(), a.getRequestedBy(), a.getDecidedBy(),
                a.getDecisionNote(), a.getExpiresAt(), a.getDecidedAt(), a.getCreatedAt()
        );
    }
}
