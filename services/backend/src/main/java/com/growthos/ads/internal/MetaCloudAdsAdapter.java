package com.growthos.ads.internal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Official Meta Marketing API adapter shell.
 * Hard-gated by growthos.ads.live-enabled=false so no accidental live advertising spend can occur.
 */
@Component
class MetaCloudAdsAdapter implements MetaAdsAdapter {

    static final String CODE = "META_CLOUD_ADS";

    private final boolean liveEnabled;

    MetaCloudAdsAdapter(@Value("${growthos.ads.live-enabled:false}") boolean liveEnabled) {
        this.liveEnabled = liveEnabled;
    }

    @Override
    public String providerCode() {
        return CODE;
    }

    @Override
    public List<RemoteAccount> fetchAccounts(String apiVersion, String accessToken) {
        if (!liveEnabled) {
            throw new IllegalStateException("Live META_CLOUD_ADS integration is disabled by default.");
        }
        return List.of();
    }

    @Override
    public List<RemoteCampaign> fetchCampaigns(String apiVersion, String accessToken, String providerAccountId) {
        if (!liveEnabled) {
            throw new IllegalStateException("Live META_CLOUD_ADS integration is disabled by default.");
        }
        return List.of();
    }

    @Override
    public List<RemoteInsight> fetchInsights(String apiVersion, String accessToken, String providerCampaignId, String currency) {
        if (!liveEnabled) {
            throw new IllegalStateException("Live META_CLOUD_ADS integration is disabled by default.");
        }
        return List.of();
    }

    @Override
    public ActivationResult activateCampaign(
            String apiVersion, String accessToken, String providerAccountId,
            String name, String objective, long budgetMinor, String currency
    ) {
        if (!liveEnabled) {
            return new ActivationResult(false, null, "LIVE_ADS_DISABLED",
                    "Live META_CLOUD_ADS spending is disabled by default.");
        }
        return new ActivationResult(false, null, "NOT_CONFIGURED",
                "Live Meta Marketing API credentials/integration must be configured for production.");
    }

    @Override
    public boolean pauseCampaign(String apiVersion, String accessToken, String providerCampaignId) {
        return false;
    }
}
