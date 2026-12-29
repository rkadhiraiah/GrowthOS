package com.growthos.analytics.internal;

import com.growthos.ads.api.AdsAnalyticsPort;
import com.growthos.agent.api.AgentAnalyticsPort;
import com.growthos.analytics.api.AnalyticsAgentPort;
import com.growthos.booking.api.BookingAnalyticsPort;
import com.growthos.campaign.api.BroadcastAnalyticsPort;
import com.growthos.crm.api.CrmAnalyticsPort;
import com.growthos.messaging.api.MessagingAnalyticsPort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.UUID;

@Service
class DefaultAnalyticsAgentPort implements AnalyticsAgentPort {

    private final AnalyticsPeriodResolver periodResolver;
    private final AnalyticsAggregationService aggregationService;

    DefaultAnalyticsAgentPort(AnalyticsPeriodResolver periodResolver, AnalyticsAggregationService aggregationService) {
        this.periodResolver = periodResolver;
        this.aggregationService = aggregationService;
    }

    @Override
    @Transactional(readOnly = true)
    public Object getBusinessOverview(UUID tenantId, LocalDate fromDate, LocalDate toDate) {
        return aggregationService.aggregateOverview(tenantId, periodResolver.resolve(tenantId, fromDate, toDate, null));
    }

    @Override
    @Transactional(readOnly = true)
    public CrmAnalyticsPort.CrmMetrics getLeadConversionMetrics(UUID tenantId, LocalDate fromDate, LocalDate toDate) {
        var p = periodResolver.resolve(tenantId, fromDate, toDate, null);
        return aggregationService.crm(tenantId, p.fromInstant(), p.toInstant());
    }

    @Override
    @Transactional(readOnly = true)
    public BookingAnalyticsPort.BookingMetrics getBookingPerformance(UUID tenantId, LocalDate fromDate, LocalDate toDate) {
        var p = periodResolver.resolve(tenantId, fromDate, toDate, null);
        return aggregationService.bookings(tenantId, p.fromInstant(), p.toInstant());
    }

    @Override
    @Transactional(readOnly = true)
    public MessagingAnalyticsPort.MessagingMetrics getWhatsAppEngagement(UUID tenantId, LocalDate fromDate, LocalDate toDate) {
        var p = periodResolver.resolve(tenantId, fromDate, toDate, null);
        return aggregationService.messaging(tenantId, p.fromInstant(), p.toInstant());
    }

    @Override
    @Transactional(readOnly = true)
    public BroadcastAnalyticsPort.BroadcastMetrics getBroadcastPerformance(UUID tenantId, LocalDate fromDate, LocalDate toDate) {
        var p = periodResolver.resolve(tenantId, fromDate, toDate, null);
        return aggregationService.broadcasts(tenantId, p.fromInstant(), p.toInstant());
    }

    @Override
    @Transactional(readOnly = true)
    public AdsAnalyticsPort.AdsMetrics getAdvertisingROAS(UUID tenantId, LocalDate fromDate, LocalDate toDate) {
        var p = periodResolver.resolve(tenantId, fromDate, toDate, null);
        return aggregationService.ads(tenantId, p.fromInstant(), p.toInstant());
    }

    @Override
    @Transactional(readOnly = true)
    public AgentAnalyticsPort.AgentMetrics getAgentExecutionSummary(UUID tenantId, LocalDate fromDate, LocalDate toDate) {
        var p = periodResolver.resolve(tenantId, fromDate, toDate, null);
        return aggregationService.agents(tenantId, p.fromInstant(), p.toInstant());
    }
}
