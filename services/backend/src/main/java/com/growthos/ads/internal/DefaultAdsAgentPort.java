package com.growthos.ads.internal;

import com.growthos.ads.api.AdsAgentPort;
import com.growthos.shared.web.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
class DefaultAdsAgentPort implements AdsAgentPort {

    private final AdAnalyticsService analyticsService;
    private final AdAccountRepository accountRepository;
    private final AdCampaignRepository campaignRepository;
    private final AdAuditService auditService;

    DefaultAdsAgentPort(
            AdAnalyticsService analyticsService,
            AdAccountRepository accountRepository,
            AdCampaignRepository campaignRepository,
            AdAuditService auditService
    ) {
        this.analyticsService = analyticsService;
        this.accountRepository = accountRepository;
        this.campaignRepository = campaignRepository;
        this.auditService = auditService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<CampaignMetricView> readCampaignMetrics(UUID tenantId) {
        return analyticsService.buildSummary(tenantId).campaigns().stream()
                .map(c -> new CampaignMetricView(
                        c.campaignId(), c.campaignName(), c.status(), c.currency(),
                        c.impressions(), c.clicks(), c.spendMinor(), c.attributedLeads(),
                        c.attributedBookings(), c.confirmedRevenueMinor() + c.estimatedRevenueMinor(), c.roas()
                )).toList();
    }

    @Override
    @Transactional
    public DraftResult prepareCampaignDraft(
            UUID tenantId, UUID actorUserId, UUID adAccountId,
            String name, String objective, long budgetMinor, String currency,
            String creativeHeadline, String creativeBody
    ) {
        AdAccountEntity account = accountRepository.findByTenantIdAndId(tenantId, adAccountId)
                .orElseThrow(() -> new ResourceNotFoundException("Ad account not found."));
        String curr = (currency == null || currency.isBlank()) ? account.getCurrency().trim() : currency.trim();
        AdCampaignEntity saved = campaignRepository.save(new AdCampaignEntity(
                UUID.randomUUID(), tenantId, adAccountId, null, name.trim(), objective.trim(), "DRAFT",
                "DAILY", Math.max(0L, budgetMinor), curr, Map.of(), List.of("FACEBOOK_FEED", "INSTAGRAM_REELS"),
                creativeHeadline, creativeBody, "SEND_WHATSAPP_MESSAGE", null, null, null, actorUserId, Instant.now()
        ));
        auditService.recordSystem(tenantId, "AD_DRAFT_PREPARED_BY_AGENT", "AD_CAMPAIGN", saved.getId().toString(),
                Map.of("name", saved.getName(), "status", "DRAFT"));
        return new DraftResult(saved.getId(), saved.getStatus(), "Draft only; explicit human approval required before activation.");
    }

    @Override
    @Transactional(readOnly = true)
    public BudgetRecommendation recommendBudgetAdjustment(UUID tenantId, UUID campaignId) {
        AdCampaignEntity c = campaignRepository.findByTenantIdAndId(tenantId, campaignId)
                .orElseThrow(() -> new ResourceNotFoundException("Ad campaign not found."));
        var metricOpt = readCampaignMetrics(tenantId).stream()
                .filter(m -> m.campaignId().equals(campaignId)).findFirst();
        Double roas = metricOpt.map(CampaignMetricView::roas).orElse(null);
        long current = c.getBudgetMinor();
        if (roas != null && roas >= 2.0) {
            return new BudgetRecommendation(campaignId, "INCREASE", current, Math.round(current * 1.15),
                    c.getCurrency().trim(), "Observed ROAS >= 2.0x; consider +15% after human approval.", true);
        }
        return new BudgetRecommendation(campaignId, "HOLD", current, current,
                c.getCurrency().trim(), "Insufficient positive ROAS signal; maintain current budget.", true);
    }
}
