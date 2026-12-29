package com.growthos.analytics.internal;

import com.growthos.ads.api.AdsAnalyticsPort;
import com.growthos.agent.api.AgentAnalyticsPort;
import com.growthos.booking.api.BookingAnalyticsPort;
import com.growthos.campaign.api.BroadcastAnalyticsPort;
import com.growthos.crm.api.CrmAnalyticsPort;
import com.growthos.messaging.api.MessagingAnalyticsPort;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class AnalyticsDtos {

    private AnalyticsDtos() {}

    public record PeriodMetadata(
            UUID tenantId, LocalDate fromDate, LocalDate toDate,
            Instant fromInstant, Instant toInstant, String businessTimezone,
            Instant computedAt, String dataSource
    ) {}

    public record DomainEnvelope<T>(PeriodMetadata metadata, T metrics) {}

    public record OverviewResponse(
            PeriodMetadata metadata,
            CrmAnalyticsPort.CrmMetrics crm,
            MessagingAnalyticsPort.MessagingMetrics messaging,
            BookingAnalyticsPort.BookingMetrics bookings,
            BroadcastAnalyticsPort.BroadcastMetrics broadcasts,
            AdsAnalyticsPort.AdsMetrics ads,
            AgentAnalyticsPort.AgentMetrics agents
    ) {}

    public record WidgetDefinition(
            String widgetType, String label, String description,
            List<String> allowedMetricKeys, int defaultColSpan, int defaultRowSpan
    ) {}

    public record TemplateResponse(
            UUID id, String templateKey, String name, String description,
            String businessType, List<Map<String, Object>> layoutJson
    ) {}

    public record WidgetResponse(
            UUID id, UUID dashboardId, String widgetType, String title, String metricKey,
            int positionOrder, int colSpan, int rowSpan, boolean visible,
            Map<String, Object> configJson, List<String> allowedRolesJson
    ) {}

    public record DashboardResponse(
            UUID id, UUID ownerUserId, String templateKey, String name, String description,
            String visibility, List<String> allowedRolesJson, boolean isDefault,
            long version, Instant createdAt, Instant updatedAt, List<WidgetResponse> widgets
    ) {}

    public record ReportExportResponse(
            UUID id, String domain, String format, Instant periodFrom, Instant periodTo,
            String businessTimezone, String status, int rowCount, String contentCsv, Instant createdAt
    ) {}
}
