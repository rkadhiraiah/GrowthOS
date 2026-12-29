package com.growthos.analytics.internal;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Validates dashboard widget types, metric keys, grid spans, and config JSON.
 * Blocks unsafe keys (script, html, sql, code, query, eval).
 */
@Component
public class DashboardLayoutValidator {

    private static final Set<String> ALLOWED_CONFIG_KEYS = Set.of(
            "subtitle", "currency", "accent", "showTrend", "compact", "limit"
    );

    public String validateWidgetType(String raw) {
        String type = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        if (!WidgetRegistry.ALLOWED_WIDGET_TYPES.contains(type)) {
            throw new IllegalArgumentException("Unsupported widget type: " + raw);
        }
        return type;
    }

    public String validateMetricKey(String raw) {
        String key = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        if (!WidgetRegistry.ALLOWED_METRIC_KEYS.contains(key)) {
            throw new IllegalArgumentException("Unsupported metric key: " + raw);
        }
        return key;
    }

    public int validateColSpan(Integer raw) {
        int val = raw == null ? 6 : raw;
        if (val < 1 || val > 12) {
            throw new IllegalArgumentException("colSpan must be between 1 and 12.");
        }
        return val;
    }

    public int validateRowSpan(Integer raw) {
        int val = raw == null ? 1 : raw;
        if (val < 1 || val > 4) {
            throw new IllegalArgumentException("rowSpan must be between 1 and 4.");
        }
        return val;
    }

    public Map<String, Object> validateConfig(Map<String, Object> raw) {
        Map<String, Object> clean = new LinkedHashMap<>();
        if (raw == null) return clean;
        for (Map.Entry<String, Object> e : raw.entrySet()) {
            String key = e.getKey() == null ? "" : e.getKey().trim();
            if (!ALLOWED_CONFIG_KEYS.contains(key)) {
                throw new IllegalArgumentException("Unsupported widget config key: " + key);
            }
            if (e.getValue() != null) {
                clean.put(key, e.getValue());
            }
        }
        return clean;
    }
}
