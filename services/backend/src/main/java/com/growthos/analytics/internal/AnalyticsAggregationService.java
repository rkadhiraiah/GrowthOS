package com.growthos.analytics.internal;

import com.growthos.ads.api.AdsAnalyticsPort;
import com.growthos.agent.api.AgentAnalyticsPort;
import com.growthos.booking.api.BookingAnalyticsPort;
import com.growthos.campaign.api.BroadcastAnalyticsPort;
import com.growthos.crm.api.CrmAnalyticsPort;
import com.growthos.messaging.api.MessagingAnalyticsPort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class AnalyticsAggregationService {

    private final CrmAnalyticsPort crmPort;
    private final MessagingAnalyticsPort messagingPort;
    private final BookingAnalyticsPort bookingPort;
    private final BroadcastAnalyticsPort broadcastPort;
    private final AdsAnalyticsPort adsPort;
    private final AgentAnalyticsPort agentPort;

    AnalyticsAggregationService(
            CrmAnalyticsPort crmPort,
            MessagingAnalyticsPort messagingPort,
            BookingAnalyticsPort bookingPort,
            BroadcastAnalyticsPort broadcastPort,
            AdsAnalyticsPort adsPort,
            AgentAnalyticsPort agentPort
    ) {
        this.crmPort = crmPort;
        this.messagingPort = messagingPort;
        this.bookingPort = bookingPort;
        this.broadcastPort = broadcastPort;
        this.adsPort = adsPort;
        this.agentPort = agentPort;
    }

    @Transactional(readOnly = true)
    AnalyticsDtos.OverviewResponse aggregateOverview(UUID tenantId, AnalyticsPeriodResolver.ResolvedPeriod period) {
        Instant now = Instant.now();
        var meta = new AnalyticsDtos.PeriodMetadata(
                tenantId, period.fromDate(), period.toDate(), period.fromInstant(), period.toInstant(),
                period.timezone(), now, "MODULE_PORTS_REALTIME_DB"
        );
        return new AnalyticsDtos.OverviewResponse(
                meta,
                crmPort.summarize(tenantId, period.fromInstant(), period.toInstant()),
                messagingPort.summarize(tenantId, period.fromInstant(), period.toInstant()),
                bookingPort.summarize(tenantId, period.fromInstant(), period.toInstant()),
                broadcastPort.summarize(tenantId, period.fromInstant(), period.toInstant()),
                adsPort.summarize(tenantId, period.fromInstant(), period.toInstant()),
                agentPort.summarize(tenantId, period.fromInstant(), period.toInstant())
        );
    }

    @Transactional(readOnly = true)
    CrmAnalyticsPort.CrmMetrics crm(UUID tenantId, Instant from, Instant to) { return crmPort.summarize(tenantId, from, to); }

    @Transactional(readOnly = true)
    MessagingAnalyticsPort.MessagingMetrics messaging(UUID tenantId, Instant from, Instant to) { return messagingPort.summarize(tenantId, from, to); }

    @Transactional(readOnly = true)
    BookingAnalyticsPort.BookingMetrics bookings(UUID tenantId, Instant from, Instant to) { return bookingPort.summarize(tenantId, from, to); }

    @Transactional(readOnly = true)
    BroadcastAnalyticsPort.BroadcastMetrics broadcasts(UUID tenantId, Instant from, Instant to) { return broadcastPort.summarize(tenantId, from, to); }

    @Transactional(readOnly = true)
    AdsAnalyticsPort.AdsMetrics ads(UUID tenantId, Instant from, Instant to) { return adsPort.summarize(tenantId, from, to); }

    @Transactional(readOnly = true)
    AgentAnalyticsPort.AgentMetrics agents(UUID tenantId, Instant from, Instant to) { return agentPort.summarize(tenantId, from, to); }
}
