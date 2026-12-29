package com.growthos.analytics.internal;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * Registry of approved dashboard widget types and metric keys.
 * Arbitrary JavaScript, HTML, or SQL widgets are strictly prohibited.
 */
@Component
public class WidgetRegistry {

    public static final Set<String> ALLOWED_WIDGET_TYPES = Set.of(
            "KPI_CARD", "LINE_CHART", "BAR_CHART", "PIE_CHART",
            "FUNNEL", "DATA_TABLE", "STATUS_SUMMARY", "ACTIVITY_FEED"
    );

    public static final Set<String> ALLOWED_METRIC_KEYS = Set.of(
            "crm.customers", "crm.leads_by_status",
            "messaging.summary",
            "bookings.summary", "bookings.revenue",
            "broadcasts.summary",
            "ads.summary", "ads.roas", "ads.conversions",
            "agents.summary"
    );

    public List<AnalyticsDtos.WidgetDefinition> catalog() {
        List<String> allMetrics = ALLOWED_METRIC_KEYS.stream().sorted().toList();
        return List.of(
                new AnalyticsDtos.WidgetDefinition("KPI_CARD", "KPI Card", "Compact headline metric card.", allMetrics, 4, 1),
                new AnalyticsDtos.WidgetDefinition("STATUS_SUMMARY", "Status Summary", "Grouped status breakdown across modules.", allMetrics, 6, 1),
                new AnalyticsDtos.WidgetDefinition("FUNNEL", "Funnel", "Lead or conversion stage progression.", List.of("crm.leads_by_status", "bookings.summary", "ads.conversions"), 6, 1),
                new AnalyticsDtos.WidgetDefinition("BAR_CHART", "Bar Chart", "Simple bar visualization for category counts.", allMetrics, 6, 1),
                new AnalyticsDtos.WidgetDefinition("PIE_CHART", "Pie Chart", "Proportional distribution chart.", allMetrics, 6, 1),
                new AnalyticsDtos.WidgetDefinition("LINE_CHART", "Line Chart", "Period trend display.", allMetrics, 12, 1),
                new AnalyticsDtos.WidgetDefinition("DATA_TABLE", "Data Table", "Tabular currency-aware breakdown.", allMetrics, 6, 1),
                new AnalyticsDtos.WidgetDefinition("ACTIVITY_FEED", "Activity Feed", "Recent operational and AI execution summary.", List.of("agents.summary", "broadcasts.summary", "messaging.summary"), 12, 1)
        );
    }
}
