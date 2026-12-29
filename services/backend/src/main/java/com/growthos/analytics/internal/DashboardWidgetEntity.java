package com.growthos.analytics.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "dashboard_widgets")
class DashboardWidgetEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "dashboard_id", nullable = false)
    private UUID dashboardId;

    @Column(name = "widget_type", nullable = false, length = 32)
    private String widgetType;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(name = "metric_key", nullable = false, length = 80)
    private String metricKey;

    @Column(name = "position_order", nullable = false)
    private int positionOrder;

    @Column(name = "col_span", nullable = false)
    private int colSpan;

    @Column(name = "row_span", nullable = false)
    private int rowSpan;

    @Column(nullable = false)
    private boolean visible;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "config_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> configJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "allowed_roles_json", nullable = false, columnDefinition = "jsonb")
    private List<String> allowedRolesJson;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected DashboardWidgetEntity() {}

    DashboardWidgetEntity(
            UUID id, UUID tenantId, UUID dashboardId, String widgetType, String title, String metricKey,
            int positionOrder, int colSpan, int rowSpan, boolean visible,
            Map<String, Object> configJson, List<String> allowedRolesJson, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.dashboardId = dashboardId;
        this.widgetType = widgetType;
        this.title = title;
        this.metricKey = metricKey;
        this.positionOrder = positionOrder;
        this.colSpan = colSpan;
        this.rowSpan = rowSpan;
        this.visible = visible;
        this.configJson = configJson == null ? Map.of() : configJson;
        this.allowedRolesJson = allowedRolesJson == null ? List.of() : allowedRolesJson;
        this.createdAt = now;
        this.updatedAt = now;
    }

    void update(
            String title, String metricKey, Integer positionOrder, Integer colSpan, Integer rowSpan,
            Boolean visible, Map<String, Object> configJson, List<String> allowedRolesJson, Instant now
    ) {
        if (title != null) this.title = title;
        if (metricKey != null) this.metricKey = metricKey;
        if (positionOrder != null) this.positionOrder = positionOrder;
        if (colSpan != null) this.colSpan = colSpan;
        if (rowSpan != null) this.rowSpan = rowSpan;
        if (visible != null) this.visible = visible;
        if (configJson != null) this.configJson = configJson;
        if (allowedRolesJson != null) this.allowedRolesJson = allowedRolesJson;
        this.updatedAt = now;
    }

    UUID getId() { return id; }
    UUID getTenantId() { return tenantId; }
    UUID getDashboardId() { return dashboardId; }
    String getWidgetType() { return widgetType; }
    String getTitle() { return title; }
    String getMetricKey() { return metricKey; }
    int getPositionOrder() { return positionOrder; }
    int getColSpan() { return colSpan; }
    int getRowSpan() { return rowSpan; }
    boolean isVisible() { return visible; }
    Map<String, Object> getConfigJson() { return configJson; }
    List<String> getAllowedRolesJson() { return allowedRolesJson; }
}
