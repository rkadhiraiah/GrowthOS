package com.growthos.ads.internal;

import java.time.LocalDate;
import java.util.List;

/**
 * Provider abstraction for official Meta Marketing API operations.
 * MockMetaAdsAdapter runs locally with zero spend or live credentials.
 */
public interface MetaAdsAdapter {

    String providerCode();

    List<RemoteAccount> fetchAccounts(String apiVersion, String accessToken);

    List<RemoteCampaign> fetchCampaigns(String apiVersion, String accessToken, String providerAccountId);

    List<RemoteInsight> fetchInsights(String apiVersion, String accessToken, String providerCampaignId, String currency);

    ActivationResult activateCampaign(String apiVersion, String accessToken, String providerAccountId, String name, String objective, long budgetMinor, String currency);

    boolean pauseCampaign(String apiVersion, String accessToken, String providerCampaignId);

    record RemoteAccount(String providerAccountId, String name, String currency, String timezone, String status, long dailySpendCapMinor) {}

    record RemoteCampaign(String providerCampaignId, String name, String objective, String status, long budgetMinor, String currency) {}

    record RemoteInsight(LocalDate metricDate, long impressions, long clicks, long spendMinor, String currency, long providerLeads, String sourceKind) {}

    record ActivationResult(boolean success, String providerCampaignId, String errorCode, String errorMessage) {}
}
