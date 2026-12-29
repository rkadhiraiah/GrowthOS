package com.growthos.ads.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.shared.crypto.SecretCipher;
import com.growthos.shared.web.ConflictException;
import com.growthos.shared.web.ResourceNotFoundException;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class AdCampaignService {

    private final AdCampaignRepository campaignRepository;
    private final AdAccountRepository accountRepository;
    private final AdConnectionRepository connectionRepository;
    private final AdApprovalService approvalService;
    private final SecretCipher secretCipher;
    private final TenantAuthorizationService tenantAuth;
    private final AdAuditService auditService;
    private final Map<String, MetaAdsAdapter> adapters;
    private final boolean liveEnabled;

    AdCampaignService(
            AdCampaignRepository campaignRepository,
            AdAccountRepository accountRepository,
            AdConnectionRepository connectionRepository,
            AdApprovalService approvalService,
            SecretCipher secretCipher,
            TenantAuthorizationService tenantAuth,
            AdAuditService auditService,
            List<MetaAdsAdapter> adapterList,
            @Value("${growthos.ads.live-enabled:false}") boolean liveEnabled
    ) {
        this.campaignRepository = campaignRepository;
        this.accountRepository = accountRepository;
        this.connectionRepository = connectionRepository;
        this.approvalService = approvalService;
        this.secretCipher = secretCipher;
        this.tenantAuth = tenantAuth;
        this.auditService = auditService;
        this.liveEnabled = liveEnabled;
        this.adapters = adapterList.stream().collect(Collectors.toMap(MetaAdsAdapter::providerCode, a -> a));
    }

    @Transactional(readOnly = true)
    public List<AdsDtos.CampaignResponse> list(AuthenticatedUser actor, UUID tenantId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        return campaignRepository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(AdCampaignService::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public AdsDtos.CampaignResponse get(AuthenticatedUser actor, UUID tenantId, UUID campaignId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        return toResponse(load(tenantId, campaignId));
    }

    @Transactional
    public AdsDtos.CampaignResponse createDraft(
            AuthenticatedUser actor, UUID tenantId, UUID adAccountId, String name, String objective,
            String budgetType, long budgetMinor, String currency, Map<String, Object> audience,
            List<String> placements, String creativeHeadline, String creativeBody, String creativeCta,
            String destinationUrl, Instant startAt, Instant endAt
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        AdAccountEntity account = accountRepository.findByTenantIdAndId(tenantId, adAccountId)
                .orElseThrow(() -> new ResourceNotFoundException("Ad account not found."));
        if (budgetMinor < 0) {
            throw new IllegalArgumentException("Budget must be non-negative.");
        }
        String bt = (budgetType == null || budgetType.isBlank()) ? "DAILY" : budgetType.trim().toUpperCase(Locale.ROOT);
        String curr = (currency == null || currency.isBlank()) ? account.getCurrency().trim() : currency.trim().toUpperCase(Locale.ROOT);

        Instant now = Instant.now();
        AdCampaignEntity saved = campaignRepository.save(new AdCampaignEntity(
                UUID.randomUUID(), tenantId, adAccountId, null,
                name.trim(), objective.trim().toUpperCase(Locale.ROOT), "DRAFT",
                bt, budgetMinor, curr, audience, placements,
                creativeHeadline, creativeBody,
                (creativeCta == null || creativeCta.isBlank()) ? "SEND_WHATSAPP_MESSAGE" : creativeCta.trim(),
                destinationUrl, startAt, endAt, actor.userId(), now
        ));
        auditService.record(tenantId, actor.userId().toString(), "AD_CAMPAIGN_CREATED",
                "AD_CAMPAIGN", saved.getId().toString(), Map.of("name", saved.getName(), "status", "DRAFT"));
        return toResponse(saved);
    }

    @Transactional
    public AdsDtos.CampaignResponse update(
            AuthenticatedUser actor, UUID tenantId, UUID campaignId,
            String name, String objective, Long budgetMinor, String budgetType,
            Map<String, Object> audience, List<String> placements,
            String creativeHeadline, String creativeBody, String creativeCta,
            String destinationUrl, Instant startAt, Instant endAt
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        AdCampaignEntity c = load(tenantId, campaignId);
        if (budgetMinor != null && budgetMinor < 0) {
            throw new IllegalArgumentException("Budget must be non-negative.");
        }
        Instant now = Instant.now();
        boolean invalidated = c.applyMaterialUpdate(
                name == null ? null : name.trim(),
                objective == null ? null : objective.trim().toUpperCase(Locale.ROOT),
                budgetMinor,
                budgetType == null ? null : budgetType.trim().toUpperCase(Locale.ROOT),
                audience, placements, creativeHeadline, creativeBody, creativeCta,
                destinationUrl, startAt, endAt, now
        );
        campaignRepository.save(c);
        if (invalidated) {
            approvalService.invalidateOpenApprovals(tenantId, campaignId, now);
            auditService.record(tenantId, actor.userId().toString(), "AD_APPROVAL_INVALIDATED_ON_EDIT",
                    "AD_CAMPAIGN", campaignId.toString(), Map.of("newStatus", c.getStatus()));
        } else {
            auditService.record(tenantId, actor.userId().toString(), "AD_CAMPAIGN_UPDATED",
                    "AD_CAMPAIGN", campaignId.toString(), Map.of("status", c.getStatus()));
        }
        return toResponse(c);
    }

    @Transactional
    public AdsDtos.CampaignResponse activate(AuthenticatedUser actor, UUID tenantId, UUID campaignId) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        AdCampaignEntity c = load(tenantId, campaignId);
        if (!"APPROVED".equals(c.getStatus()) || c.getApprovalSnapshotSha256() == null) {
            auditService.recordSecurity(tenantId, actor.userId().toString(),
                    "AD_ACTIVATION_BLOCKED_UNAPPROVED", "AD_CAMPAIGN", campaignId.toString(),
                    Map.of("status", c.getStatus()));
            throw new ConflictException("Campaign must be APPROVED with an intact snapshot before activation.");
        }

        AdAccountEntity account = accountRepository.findByTenantIdAndId(tenantId, c.getAdAccountId())
                .orElseThrow(() -> new ResourceNotFoundException("Ad account not found."));
        AdConnectionEntity conn = connectionRepository.findByTenantIdAndId(tenantId, account.getConnectionId())
                .orElseThrow(() -> new ResourceNotFoundException("Ad connection not found."));

        // Re-verify approval snapshot hash immediately before execution.
        String currentHash = AdCanonicalHasher.sha256(approvalService.buildSnapshot(c, account));
        if (!currentHash.equals(c.getApprovalSnapshotSha256().trim())) {
            throw new ConflictException("Campaign snapshot mismatch; re-approval required.");
        }

        if (MetaCloudAdsAdapter.CODE.equals(conn.getProvider()) && !liveEnabled) {
            throw new ConflictException("Live META_CLOUD_ADS spending is disabled by default.");
        }

        MetaAdsAdapter adapter = adapters.get(conn.getProvider());
        if (adapter == null) {
            throw new ConflictException("No adapter registered for provider: " + conn.getProvider());
        }

        MetaAdsAdapter.ActivationResult res = adapter.activateCampaign(
                conn.getApiVersion(),
                secretCipher.decrypt(conn.getEncryptedAccessToken()),
                account.getProviderAccountId(),
                c.getName(), c.getObjective(), c.getBudgetMinor(), c.getCurrency().trim()
        );
        if (!res.success()) {
            throw new ConflictException("Activation failed: " + res.errorMessage());
        }

        Instant now = Instant.now();
        c.markActive(res.providerCampaignId(), now);
        campaignRepository.save(c);
        auditService.record(tenantId, actor.userId().toString(), "AD_CAMPAIGN_ACTIVATED",
                "AD_CAMPAIGN", campaignId.toString(),
                Map.of("provider", conn.getProvider(), "providerCampaignId", c.getProviderCampaignId()));
        return toResponse(c);
    }

    @Transactional
    public AdsDtos.CampaignResponse pause(AuthenticatedUser actor, UUID tenantId, UUID campaignId) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        AdCampaignEntity c = load(tenantId, campaignId);
        if (!"ACTIVE".equals(c.getStatus()) && !"APPROVED".equals(c.getStatus())) {
            throw new ConflictException("Only ACTIVE or APPROVED campaigns can be paused.");
        }
        c.markPaused(Instant.now());
        campaignRepository.save(c);
        auditService.record(tenantId, actor.userId().toString(), "AD_CAMPAIGN_PAUSED",
                "AD_CAMPAIGN", campaignId.toString(), Map.of());
        return toResponse(c);
    }

    AdCampaignEntity load(UUID tenantId, UUID campaignId) {
        return campaignRepository.findByTenantIdAndId(tenantId, campaignId)
                .orElseThrow(() -> new ResourceNotFoundException("Ad campaign not found."));
    }

    static AdsDtos.CampaignResponse toResponse(AdCampaignEntity c) {
        return new AdsDtos.CampaignResponse(
                c.getId(), c.getAdAccountId(), c.getProviderCampaignId(), c.getName(),
                c.getObjective(), c.getStatus(), c.getBudgetType(), c.getBudgetMinor(),
                c.getCurrency().trim(), c.getAudienceJson(), c.getPlacementsJson(),
                c.getCreativeHeadline(), c.getCreativeBody(), c.getCreativeCta(),
                c.getDestinationUrl(), c.getStartAt(), c.getEndAt(),
                c.getApprovalSnapshotSha256() == null ? null : c.getApprovalSnapshotSha256().trim(),
                c.getApprovedAt(), c.getActivatedAt(), c.getCreatedAt()
        );
    }
}
