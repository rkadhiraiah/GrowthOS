package com.growthos.analytics.internal;

import com.growthos.ads.api.AdsAnalyticsPort;
import com.growthos.agent.api.AgentAnalyticsPort;
import com.growthos.booking.api.BookingAnalyticsPort;
import com.growthos.campaign.api.BroadcastAnalyticsPort;
import com.growthos.crm.api.CrmAnalyticsPort;
import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.messaging.api.MessagingAnalyticsPort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Service
public class AnalyticsQueryService {

    private final AnalyticsAuthorizationService authService;
    private final AnalyticsPeriodResolver periodResolver;
    private final AnalyticsAggregationService aggregationService;

    AnalyticsQueryService(
            AnalyticsAuthorizationService authService,
            AnalyticsPeriodResolver periodResolver,
            AnalyticsAggregationService aggregationService
    ) {
        this.authService = authService;
        this.periodResolver = periodResolver;
        this.aggregationService = aggregationService;
    }

    @Transactional(readOnly = true)
    public AnalyticsDtos.OverviewResponse overview(AuthenticatedUser actor, UUID tenantId, LocalDate fromDate, LocalDate toDate, String timezone) {
        authService.requireViewer(actor, tenantId);
        return aggregationService.aggregateOverview(tenantId, periodResolver.resolve(tenantId, fromDate, toDate, timezone));
    }

    @Transactional(readOnly = true)
    public AnalyticsDtos.DomainEnvelope<CrmAnalyticsPort.CrmMetrics> crm(AuthenticatedUser actor, UUID tenantId, LocalDate from, LocalDate to, String tz) {
        authService.requireViewer(actor, tenantId);
        var p = periodResolver.resolve(tenantId, from, to, tz);
        return new AnalyticsDtos.DomainEnvelope<>(meta(tenantId, p, "CRM_DB"), aggregationService.crm(tenantId, p.fromInstant(), p.toInstant()));
    }

    @Transactional(readOnly = true)
    public AnalyticsDtos.DomainEnvelope<MessagingAnalyticsPort.MessagingMetrics> messaging(AuthenticatedUser actor, UUID tenantId, LocalDate from, LocalDate to, String tz) {
        authService.requireViewer(actor, tenantId);
        var p = periodResolver.resolve(tenantId, from, to, tz);
        return new AnalyticsDtos.DomainEnvelope<>(meta(tenantId, p, "MESSAGING_DB"), aggregationService.messaging(tenantId, p.fromInstant(), p.toInstant()));
    }

    @Transactional(readOnly = true)
    public AnalyticsDtos.DomainEnvelope<BookingAnalyticsPort.BookingMetrics> bookings(AuthenticatedUser actor, UUID tenantId, LocalDate from, LocalDate to, String tz) {
        authService.requireViewer(actor, tenantId);
        var p = periodResolver.resolve(tenantId, from, to, tz);
        return new AnalyticsDtos.DomainEnvelope<>(meta(tenantId, p, "BOOKING_DB"), aggregationService.bookings(tenantId, p.fromInstant(), p.toInstant()));
    }

    @Transactional(readOnly = true)
    public AnalyticsDtos.DomainEnvelope<BroadcastAnalyticsPort.BroadcastMetrics> broadcasts(AuthenticatedUser actor, UUID tenantId, LocalDate from, LocalDate to, String tz) {
        authService.requireViewer(actor, tenantId);
        var p = periodResolver.resolve(tenantId, from, to, tz);
        return new AnalyticsDtos.DomainEnvelope<>(meta(tenantId, p, "CAMPAIGN_DB"), aggregationService.broadcasts(tenantId, p.fromInstant(), p.toInstant()));
    }

    @Transactional(readOnly = true)
    public AnalyticsDtos.DomainEnvelope<AdsAnalyticsPort.AdsMetrics> ads(AuthenticatedUser actor, UUID tenantId, LocalDate from, LocalDate to, String tz) {
        authService.requireViewer(actor, tenantId);
        var p = periodResolver.resolve(tenantId, from, to, tz);
        return new AnalyticsDtos.DomainEnvelope<>(meta(tenantId, p, "ADS_DB"), aggregationService.ads(tenantId, p.fromInstant(), p.toInstant()));
    }

    @Transactional(readOnly = true)
    public AnalyticsDtos.DomainEnvelope<AgentAnalyticsPort.AgentMetrics> agents(AuthenticatedUser actor, UUID tenantId, LocalDate from, LocalDate to, String tz) {
        authService.requireViewer(actor, tenantId);
        var p = periodResolver.resolve(tenantId, from, to, tz);
        return new AnalyticsDtos.DomainEnvelope<>(meta(tenantId, p, "AGENT_DB"), aggregationService.agents(tenantId, p.fromInstant(), p.toInstant()));
    }

    private AnalyticsDtos.PeriodMetadata meta(UUID tenantId, AnalyticsPeriodResolver.ResolvedPeriod p, String src) {
        return new AnalyticsDtos.PeriodMetadata(tenantId, p.fromDate(), p.toDate(), p.fromInstant(), p.toInstant(), p.timezone(), Instant.now(), src);
    }
}
