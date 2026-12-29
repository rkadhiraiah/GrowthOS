package com.growthos.analytics.api;

import com.growthos.ads.api.AdsAnalyticsPort;
import com.growthos.agent.api.AgentAnalyticsPort;
import com.growthos.booking.api.BookingAnalyticsPort;
import com.growthos.campaign.api.BroadcastAnalyticsPort;
import com.growthos.crm.api.CrmAnalyticsPort;
import com.growthos.messaging.api.MessagingAnalyticsPort;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Strictly read-only analytics tool interface for future Agentic AI callers.
 * Zero customer PII, zero arbitrary SQL, zero mutations.
 */
public interface AnalyticsAgentPort {

    Object getBusinessOverview(UUID tenantId, LocalDate fromDate, LocalDate toDate);

    CrmAnalyticsPort.CrmMetrics getLeadConversionMetrics(UUID tenantId, LocalDate fromDate, LocalDate toDate);

    BookingAnalyticsPort.BookingMetrics getBookingPerformance(UUID tenantId, LocalDate fromDate, LocalDate toDate);

    MessagingAnalyticsPort.MessagingMetrics getWhatsAppEngagement(UUID tenantId, LocalDate fromDate, LocalDate toDate);

    BroadcastAnalyticsPort.BroadcastMetrics getBroadcastPerformance(UUID tenantId, LocalDate fromDate, LocalDate toDate);

    AdsAnalyticsPort.AdsMetrics getAdvertisingROAS(UUID tenantId, LocalDate fromDate, LocalDate toDate);

    AgentAnalyticsPort.AgentMetrics getAgentExecutionSummary(UUID tenantId, LocalDate fromDate, LocalDate toDate);
}
