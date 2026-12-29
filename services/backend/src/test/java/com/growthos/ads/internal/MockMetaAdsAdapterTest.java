package com.growthos.ads.internal;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MockMetaAdsAdapterTest {

    private final MockMetaAdsAdapter adapter = new MockMetaAdsAdapter();
    private final MetaCloudAdsAdapter cloudAdapter = new MetaCloudAdsAdapter(false);

    @Test
    void mockAdapterReturnsDeterministicAccountsCampaignsAndInsights() {
        assertThat(adapter.providerCode()).isEqualTo("MOCK_META_ADS");
        var accounts = adapter.fetchAccounts("v22.0", "TEST_ONLY_FAKE_TOKEN");
        assertThat(accounts).hasSize(1);
        var campaigns = adapter.fetchCampaigns("v22.0", "TEST_ONLY_FAKE_TOKEN", accounts.get(0).providerAccountId());
        assertThat(campaigns).hasSize(1);
        var insights = adapter.fetchInsights("v22.0", "TEST_ONLY_FAKE_TOKEN", campaigns.get(0).providerCampaignId(), "INR");
        assertThat(insights).hasSize(2).allMatch(i -> "SIMULATED_MOCK".equals(i.sourceKind()));
        assertThat(adapter.activateCampaign("v22.0", "t", "a", "n", "OUTCOME_LEADS", 1000, "INR").success()).isTrue();
    }

    @Test
    void cloudAdapterHardBlocksActivationWhenLiveDisabled() {
        var res = cloudAdapter.activateCampaign("v22.0", "TEST_ONLY_FAKE_TOKEN", "act_1", "n", "OUTCOME_LEADS", 1000, "INR");
        assertThat(res.success()).isFalse();
        assertThat(res.errorCode()).isEqualTo("LIVE_ADS_DISABLED");
    }
}
