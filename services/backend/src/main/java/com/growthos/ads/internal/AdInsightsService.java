package com.growthos.ads.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class AdInsightsService {

    private final AdInsightRepository insightRepository;
    private final TenantAuthorizationService tenantAuth;

    AdInsightsService(AdInsightRepository insightRepository, TenantAuthorizationService tenantAuth) {
        this.insightRepository = insightRepository;
        this.tenantAuth = tenantAuth;
    }

    @Transactional(readOnly = true)
    public List<AdsDtos.InsightResponse> listForCampaign(AuthenticatedUser actor, UUID tenantId, UUID campaignId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        return insightRepository.findByTenantIdAndCampaignIdOrderByMetricDateDesc(tenantId, campaignId).stream()
                .map(i -> new AdsDtos.InsightResponse(
                        i.getId(), i.getCampaignId(), i.getMetricDate(), i.getImpressions(), i.getClicks(),
                        i.getSpendMinor(), i.getCurrency().trim(), i.getProviderLeads(), i.getSourceKind(), i.getSyncedAt()
                )).toList();
    }
}
