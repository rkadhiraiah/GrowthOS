package com.growthos.ads.internal;

import com.growthos.ads.api.AdsAnalyticsPort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
class DefaultAdsAnalyticsPort implements AdsAnalyticsPort {

    private final AdAnalyticsService adAnalyticsService;

    DefaultAdsAnalyticsPort(AdAnalyticsService adAnalyticsService) {
        this.adAnalyticsService = adAnalyticsService;
    }

    @Override
    @Transactional(readOnly = true)
    public AdsMetrics summarize(UUID tenantId, Instant from, Instant to) {
        var summary = adAnalyticsService.buildSummary(tenantId);
        return new AdsMetrics(summary.totalsByCurrency().stream()
                .map(r -> new CurrencyRow(
                        r.currency(), r.impressions(), r.clicks(), r.spendMinor(),
                        r.ctrPercent(), r.cpcMinor(), r.attributedLeads(),
                        r.attributedBookings(), r.confirmedRevenueMinor(),
                        r.estimatedRevenueMinor(), r.roas()
                )).toList());
    }
}
