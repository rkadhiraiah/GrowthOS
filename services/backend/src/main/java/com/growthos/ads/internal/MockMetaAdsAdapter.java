package com.growthos.ads.internal;

import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Zero-cost deterministic mock Meta Marketing API adapter for local development, tests, and CI.
 * Never makes external HTTP calls or spends money.
 */
@Component
class MockMetaAdsAdapter implements MetaAdsAdapter {

    static final String CODE = "MOCK_META_ADS";

    @Override
    public String providerCode() {
        return CODE;
    }

    @Override
    public List<RemoteAccount> fetchAccounts(String apiVersion, String accessToken) {
        return List.of(new RemoteAccount(
                "act_mock_100001", "GrowthOS Demo Ad Account", "INR", "Asia/Kolkata", "ACTIVE", 500000L
        ));
    }

    @Override
    public List<RemoteCampaign> fetchCampaigns(String apiVersion, String accessToken, String providerAccountId) {
        return List.of(new RemoteCampaign(
                "cmp_mock_haircut_wa", "Haircut Click-to-WhatsApp", "OUTCOME_LEADS", "PAUSED", 150000L, "INR"
        ));
    }

    @Override
    public List<RemoteInsight> fetchInsights(String apiVersion, String accessToken, String providerCampaignId, String currency) {
        LocalDate today = LocalDate.now();
        return List.of(
                new RemoteInsight(today.minusDays(1), 12000L, 360L, 180000L, currency, 18L, "SIMULATED_MOCK"),
                new RemoteInsight(today, 8000L, 240L, 120000L, currency, 12L, "SIMULATED_MOCK")
        );
    }

    @Override
    public ActivationResult activateCampaign(
            String apiVersion, String accessToken, String providerAccountId,
            String name, String objective, long budgetMinor, String currency
    ) {
        String id = "cmp_mock_" + UUID.randomUUID().toString().substring(0, 8);
        return new ActivationResult(true, id, null, null);
    }

    @Override
    public boolean pauseCampaign(String apiVersion, String accessToken, String providerCampaignId) {
        return true;
    }
}
