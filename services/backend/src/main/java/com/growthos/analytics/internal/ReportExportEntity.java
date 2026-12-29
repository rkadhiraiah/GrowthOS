package com.growthos.analytics.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "report_exports")
class ReportExportEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "requested_by", nullable = false)
    private UUID requestedBy;

    @Column(nullable = false, length = 32)
    private String domain;

    @Column(nullable = false, length = 16)
    private String format;

    @Column(name = "period_from", nullable = false)
    private Instant periodFrom;

    @Column(name = "period_to", nullable = false)
    private Instant periodTo;

    @Column(name = "business_timezone", nullable = false, length = 64)
    private String businessTimezone;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(name = "row_count", nullable = false)
    private int rowCount;

    @Column(name = "content_csv", columnDefinition = "text")
    private String contentCsv;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ReportExportEntity() {}

    ReportExportEntity(
            UUID id, UUID tenantId, UUID requestedBy, String domain, String format,
            Instant periodFrom, Instant periodTo, String businessTimezone,
            String status, int rowCount, String contentCsv, Instant now
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.requestedBy = requestedBy;
        this.domain = domain;
        this.format = format;
        this.periodFrom = periodFrom;
        this.periodTo = periodTo;
        this.businessTimezone = businessTimezone;
        this.status = status;
        this.rowCount = rowCount;
        this.contentCsv = contentCsv;
        this.createdAt = now;
    }

    UUID getId() { return id; }
    UUID getTenantId() { return tenantId; }
    String getDomain() { return domain; }
    String getFormat() { return format; }
    Instant getPeriodFrom() { return periodFrom; }
    Instant getPeriodTo() { return periodTo; }
    String getBusinessTimezone() { return businessTimezone; }
    String getStatus() { return status; }
    int getRowCount() { return rowCount; }
    String getContentCsv() { return contentCsv; }
    Instant getCreatedAt() { return createdAt; }
}
