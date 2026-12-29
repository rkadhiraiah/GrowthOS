package com.growthos.ads.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface AdsAnalyticsPort {

    AdsMetrics summarize(UUID tenantId, Instant from, Instant to);

    record CurrencyRow(
            String currency, long impressions, long clicks, long spendMinor,
            Double ctrPercent, Long cpcMinor, long attributedLeads,
            long attributedBookings, long confirmedRevenueMinor,
            long estimatedRevenueMinor, Double roas
    ) {}

    record AdsMetrics(List<CurrencyRow> byCurrency) {}
}
