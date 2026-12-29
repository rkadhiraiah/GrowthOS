package com.growthos.ads.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.shared.crypto.SecretCipher;
import com.growthos.shared.web.ResourceNotFoundException;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class AdSyncService {

    private final AdConnectionRepository connectionRepository;
    private final AdAccountRepository accountRepository;
    private final AdCampaignRepository campaignRepository;
    private final AdInsightRepository insightRepository;
    private final AdSyncJobRepository syncJobRepository;
    private final SecretCipher secretCipher;
    private final TenantAuthorizationService tenantAuth;
    private final AdAuditService auditService;
    private final Map<String, MetaAdsAdapter> adapters;

    AdSyncService(
            AdConnectionRepository connectionRepository,
            AdAccountRepository accountRepository,
            AdCampaignRepository campaignRepository,
            AdInsightRepository insightRepository,
            AdSyncJobRepository syncJobRepository,
            SecretCipher secretCipher,
            TenantAuthorizationService tenantAuth,
            AdAuditService auditService,
            List<MetaAdsAdapter> adapterList
    ) {
        this.connectionRepository = connectionRepository;
        this.accountRepository = accountRepository;
        this.campaignRepository = campaignRepository;
        this.insightRepository = insightRepository;
        this.syncJobRepository = syncJobRepository;
        this.secretCipher = secretCipher;
        this.tenantAuth = tenantAuth;
        this.auditService = auditService;
        this.adapters = adapterList.stream().collect(Collectors.toMap(MetaAdsAdapter::providerCode, a -> a));
    }

    @Transactional
    public AdsDtos.SyncJobResponse syncConnection(
            AuthenticatedUser actor, UUID tenantId, UUID connectionId, String idempotencyKey
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        String key = (idempotencyKey == null || idempotencyKey.isBlank())
                ? "sync:" + connectionId + ":" + Instant.now().toEpochMilli()
                : idempotencyKey.trim();

        var existing = syncJobRepository.findByTenantIdAndIdempotencyKey(tenantId, key);
        if (existing.isPresent()) {
            return toResponse(existing.get());
        }

        AdConnectionEntity conn = connectionRepository.findByTenantIdAndId(tenantId, connectionId)
                .orElseThrow(() -> new ResourceNotFoundException("Ad connection not found."));

        Instant now = Instant.now();
        AdSyncJobEntity job = syncJobRepository.save(new AdSyncJobEntity(UUID.randomUUID(), tenantId, connectionId, key, now));

        MetaAdsAdapter adapter = adapters.get(conn.getProvider());
        if (adapter == null) {
            job.finish("FAILED", 0, 0, 0, "No adapter for provider: " + conn.getProvider(), Instant.now());
            return toResponse(syncJobRepository.save(job));
        }

        int accCount = 0;
        int cmpCount = 0;
        int insCount = 0;
        try {
            String token = secretCipher.decrypt(conn.getEncryptedAccessToken());
            for (MetaAdsAdapter.RemoteAccount ra : adapter.fetchAccounts(conn.getApiVersion(), token)) {
                AdAccountEntity account = accountRepository
                        .findByTenantIdAndConnectionIdAndProviderAccountId(tenantId, connectionId, ra.providerAccountId())
                        .orElseGet(() -> accountRepository.save(new AdAccountEntity(
                                UUID.randomUUID(), tenantId, connectionId, ra.providerAccountId(),
                                ra.name(), ra.currency(), ra.timezone(), ra.dailySpendCapMinor(), now
                        )));
                account.markSynced(ra.name(), ra.status(), now);
                accountRepository.save(account);
                accCount++;

                for (MetaAdsAdapter.RemoteCampaign rc : adapter.fetchCampaigns(conn.getApiVersion(), token, ra.providerAccountId())) {
                    AdCampaignEntity campaign = campaignRepository
                            .findByTenantIdAndAdAccountIdAndProviderCampaignId(tenantId, account.getId(), rc.providerCampaignId())
                            .orElseGet(() -> campaignRepository.save(new AdCampaignEntity(
                                    UUID.randomUUID(), tenantId, account.getId(), rc.providerCampaignId(),
                                    rc.name(), rc.objective(), rc.status(), "DAILY", rc.budgetMinor(),
                                    rc.currency(), Map.of(), List.of("FACEBOOK_FEED", "INSTAGRAM_REELS"),
                                    rc.name(), "Synced from " + conn.getProvider(), "SEND_WHATSAPP_MESSAGE",
                                    null, null, null, actor.userId(), now
                            )));
                    campaign.markSynced(rc.name(), rc.status(), now);
                    campaignRepository.save(campaign);
                    cmpCount++;

                    for (MetaAdsAdapter.RemoteInsight ri : adapter.fetchInsights(conn.getApiVersion(), token, rc.providerCampaignId(), rc.currency())) {
                        AdInsightEntity insight = insightRepository
                                .findByTenantIdAndCampaignIdAndMetricDateAndSourceKind(tenantId, campaign.getId(), ri.metricDate(), ri.sourceKind())
                                .orElseGet(() -> new AdInsightEntity(
                                        UUID.randomUUID(), tenantId, campaign.getId(), ri.metricDate(),
                                        ri.impressions(), ri.clicks(), ri.spendMinor(), ri.currency(),
                                        ri.providerLeads(), ri.sourceKind(), now
                                ));
                        insight.update(ri.impressions(), ri.clicks(), ri.spendMinor(), ri.providerLeads(), now);
                        insightRepository.save(insight);
                        insCount++;
                    }
                }
            }
            job.finish("SUCCEEDED", accCount, cmpCount, insCount, null, Instant.now());
            auditService.record(tenantId, actor.userId().toString(), "AD_SYNC_SUCCEEDED",
                    "AD_CONNECTION", connectionId.toString(),
                    Map.of("accounts", accCount, "campaigns", cmpCount, "insights", insCount));
        } catch (Exception ex) {
            job.finish("FAILED", accCount, cmpCount, insCount, ex.getMessage(), Instant.now());
            auditService.record(tenantId, actor.userId().toString(), "AD_SYNC_FAILED",
                    "AD_CONNECTION", connectionId.toString(), Map.of("error", String.valueOf(ex.getMessage())));
        }
        return toResponse(syncJobRepository.save(job));
    }

    @Transactional(readOnly = true)
    public List<AdsDtos.SyncJobResponse> listJobs(AuthenticatedUser actor, UUID tenantId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        return syncJobRepository.findByTenantIdOrderByStartedAtDesc(tenantId).stream()
                .map(this::toResponse).toList();
    }

    private AdsDtos.SyncJobResponse toResponse(AdSyncJobEntity j) {
        return new AdsDtos.SyncJobResponse(
                j.getId(), j.getConnectionId(), j.getIdempotencyKey(), j.getStatus(),
                j.getAccountsSynced(), j.getCampaignsSynced(), j.getInsightsSynced(),
                j.getErrorMessage(), j.getStartedAt(), j.getCompletedAt()
        );
    }
}
