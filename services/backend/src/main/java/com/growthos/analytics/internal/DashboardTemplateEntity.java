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
@Table(name = "dashboard_templates")
class DashboardTemplateEntity {

    @Id
    private UUID id;

    @Column(name = "template_key", nullable = false, length = 64)
    private String templateKey;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, length = 400)
    private String description;

    @Column(name = "business_type", nullable = false, length = 64)
    private String businessType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "layout_json", nullable = false, columnDefinition = "jsonb")
    private List<Map<String, Object>> layoutJson;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected DashboardTemplateEntity() {}

    UUID getId() { return id; }
    String getTemplateKey() { return templateKey; }
    String getName() { return name; }
    String getDescription() { return description; }
    String getBusinessType() { return businessType; }
    List<Map<String, Object>> getLayoutJson() { return layoutJson; }
}
