package com.growthos.ads.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Computes advertising analytics strictly grouped by currency (never mixes currencies).
 * Guards against division by zero and distinguishes CONFIRMED vs ESTIMATED conversions.
 */
@Service
public class AdAnalyticsService {

    private final AdCampaignRepository campaignRepository;
    private final AdInsightRepository insightRepository;
    private final LeadAttributionRepository attributionRepository;
    private final ConversionEventRepository conversionRepository;
    private final TenantAuthorizationService tenantAuth;
    private final boolean liveEnabled;

    AdAnalyticsService(
            AdCampaignRepository campaignRepository,
            AdInsightRepository insightRepository,
            LeadAttributionRepository attributionRepository,
            ConversionEventRepository conversionRepository,
            TenantAuthorizationService tenantAuth,
            @Value("${growthos.ads.live-enabled:false}") boolean liveEnabled
    ) {
        this.campaignRepository = campaignRepository;
        this.insightRepository = insightRepository;
        this.attributionRepository = attributionRepository;
        this.conversionRepository = conversionRepository;
        this.tenantAuth = tenantAuth;
        this.liveEnabled = liveEnabled;
    }

    @Transactional(readOnly = true)
    public AdsDtos.AdsAnalyticsResponse summarize(AuthenticatedUser actor, UUID tenantId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        return buildSummary(tenantId);
    }

    @Transactional(readOnly = true)
    AdsDtos.AdsAnalyticsResponse buildSummary(UUID tenantId) {
        List<AdCampaignEntity> campaigns = campaignRepository.findByTenantIdOrderByCreatedAtDesc(tenantId);
        List<AdInsightEntity> insights = insightRepository.findByTenantId(tenantId);
        List<LeadAttributionEntity> attributions = attributionRepository.findByTenantIdOrderByAttributedAtDesc(tenantId);
        List<ConversionEventEntity> conversions = conversionRepository.findByTenantIdOrderByOccurredAtDesc(tenantId);

        Map<UUID, List<AdInsightEntity>> insByCamp = insights.stream().collect(Collectors.groupingBy(AdInsightEntity::getCampaignId));
        Map<UUID, List<LeadAttributionEntity>> attrByCamp = attributions.stream().collect(Collectors.groupingBy(LeadAttributionEntity::getCampaignId));
        Map<UUID, List<ConversionEventEntity>> convByCamp = conversions.stream().collect(Collectors.groupingBy(ConversionEventEntity::getCampaignId));

        List<AdsDtos.CampaignAnalyticsRow> campaignRows = new ArrayList<>();
        Map<String, Accumulator> byCurrency = new TreeMap<>();

        for (AdCampaignEntity c : campaigns) {
            String curr = c.getCurrency().trim();
            long imp = 0, clk = 0, spd = 0;
            String sourceKind = "NONE";
            for (AdInsightEntity i : insByCamp.getOrDefault(c.getId(), List.of())) {
                imp += i.getImpressions();
                clk += i.getClicks();
                spd += i.getSpendMinor();
                sourceKind = i.getSourceKind();
            }

            List<LeadAttributionEntity> cAttrs = attrByCamp.getOrDefault(c.getId(), List.of());
            long cLeads = cAttrs.size();
            long cConfirmedLeads = cAttrs.stream().filter(a -> "CONFIRMED".equals(a.getAttributionConfidence())).count();
            long cEstimatedLeads = cLeads - cConfirmedLeads;

            Set<UUID> bookedIds = new java.util.HashSet<>();
            long confRev = 0, estRev = 0;
            for (ConversionEventEntity e : convByCamp.getOrDefault(c.getId(), List.of())) {
                if ("BOOKING_CONFIRMED".equals(e.getEventType()) || "BOOKING_COMPLETED".equals(e.getEventType())) {
                    if (e.getBookingId() != null && bookedIds.add(e.getBookingId())) {
                        if ("CONFIRMED".equals(e.getConfirmationStatus())) {
                            confRev += e.getRevenueMinor();
                        } else {
                            estRev += e.getRevenueMinor();
                        }
                    }
                }
            }
            long cBookings = bookedIds.size();

            campaignRows.add(new AdsDtos.CampaignAnalyticsRow(
                    c.getId(), c.getName(), c.getStatus(), curr, sourceKind,
                    imp, clk, spd,
                    ctr(clk, imp), cpc(spd, clk),
                    cLeads, ratioFloor(spd, cLeads),
                    cBookings, ratioFloor(spd, cBookings),
                    confRev, estRev,
                    roas(confRev + estRev, spd)
            ));

            Accumulator acc = byCurrency.computeIfAbsent(curr, k -> new Accumulator());
            acc.impressions += imp;
            acc.clicks += clk;
            acc.spendMinor += spd;
            acc.leads += cLeads;
            acc.confirmedLeads += cConfirmedLeads;
            acc.estimatedLeads += cEstimatedLeads;
            acc.bookings += cBookings;
            acc.confirmedRevenueMinor += confRev;
            acc.estimatedRevenueMinor += estRev;
        }

        List<AdsDtos.CurrencyAnalyticsRow> totals = new ArrayList<>();
        for (Map.Entry<String, Accumulator> e : byCurrency.entrySet()) {
            Accumulator a = e.getValue();
            totals.add(new AdsDtos.CurrencyAnalyticsRow(
                    e.getKey(), a.impressions, a.clicks, a.spendMinor,
                    ctr(a.clicks, a.impressions), cpc(a.spendMinor, a.clicks),
                    a.leads, a.confirmedLeads, a.estimatedLeads, ratioFloor(a.spendMinor, a.leads),
                    a.bookings, ratioFloor(a.spendMinor, a.bookings),
                    a.confirmedRevenueMinor, a.estimatedRevenueMinor,
                    roas(a.confirmedRevenueMinor + a.estimatedRevenueMinor, a.spendMinor),
                    "SEPARATED_BY_CURRENCY"
            ));
        }

        return new AdsDtos.AdsAnalyticsResponse(
                liveEnabled, liveEnabled ? "LIVE_ALLOWED" : "MOCK_ONLY_DEFAULT",
                totals, campaignRows
        );
    }

    static Double ctr(long clicks, long impressions) {
        if (impressions <= 0) return null;
        return BigDecimal.valueOf(clicks * 100.0).divide(BigDecimal.valueOf(impressions), 2, RoundingMode.HALF_UP).doubleValue();
    }

    static Long cpc(long spendMinor, long clicks) {
        return ratioFloor(spendMinor, clicks);
    }

    static Long ratioFloor(long numerator, long denominator) {
        if (denominator <= 0) return null;
        return numerator / denominator;
    }

    static Double roas(long revenueMinor, long spendMinor) {
        if (spendMinor <= 0) return null;
        return BigDecimal.valueOf(revenueMinor).divide(BigDecimal.valueOf(spendMinor), 2, RoundingMode.HALF_UP).doubleValue();
    }

    private static final class Accumulator {
        long impressions, clicks, spendMinor;
        long leads, confirmedLeads, estimatedLeads;
        long bookings, confirmedRevenueMinor, estimatedRevenueMinor;
    }
}
