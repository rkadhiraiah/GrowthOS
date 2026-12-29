package com.growthos.messaging.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "message_templates")
class MessageTemplateEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "channel_connection_id", nullable = false)
    private UUID channelConnectionId;

    @Column(name = "template_name", nullable = false, length = 160)
    private String templateName;

    @Column(nullable = false, length = 16)
    private String language;

    @Column(nullable = false, length = 24)
    private String category;

    @Column(name = "body_template", nullable = false, columnDefinition = "text")
    private String bodyTemplate;

    @Column(name = "approval_status", nullable = false, length = 24)
    private String approvalStatus;

    @Column(name = "estimated_unit_cost_minor", nullable = false)
    private long estimatedUnitCostMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MessageTemplateEntity() {}

    MessageTemplateEntity(
            UUID id, UUID tenantId, UUID channelConnectionId, String templateName,
            String language, String category, String bodyTemplate, String approvalStatus,
            long estimatedUnitCostMinor, String currency, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.channelConnectionId = channelConnectionId;
        this.templateName = templateName;
        this.language = language;
        this.category = category;
        this.bodyTemplate = bodyTemplate;
        this.approvalStatus = approvalStatus;
        this.estimatedUnitCostMinor = estimatedUnitCostMinor;
        this.currency = currency;
        this.createdAt = now;
        this.updatedAt = now;
    }

    UUID getId() { return id; }
    UUID getTenantId() { return tenantId; }
    UUID getChannelConnectionId() { return channelConnectionId; }
    String getTemplateName() { return templateName; }
    String getLanguage() { return language; }
    String getCategory() { return category; }
    String getBodyTemplate() { return bodyTemplate; }
    String getApprovalStatus() { return approvalStatus; }
    long getEstimatedUnitCostMinor() { return estimatedUnitCostMinor; }
    String getCurrency() { return currency; }
}
