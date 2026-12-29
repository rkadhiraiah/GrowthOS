package com.growthos.analytics.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.shared.audit.AuditService;
import com.growthos.shared.web.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Generates tenant-scoped CSV analytics exports with formula-injection neutralization.
 * Zero arbitrary SQL or raw customer PII included.
 */
@Service
public class ReportExportService {

    private static final Set<String> ALLOWED_DOMAINS = Set.of(
            "OVERVIEW", "CRM", "MESSAGING", "BOOKINGS", "BROADCASTS", "ADS", "AGENTS"
    );

    private final ReportExportRepository exportRepository;
    private final AnalyticsAuthorizationService authService;
    private final AnalyticsPeriodResolver periodResolver;
    private final AnalyticsAggregationService aggregationService;
    private final AuditService auditService;

    ReportExportService(
            ReportExportRepository exportRepository,
            AnalyticsAuthorizationService authService,
            AnalyticsPeriodResolver periodResolver,
            AnalyticsAggregationService aggregationService,
            AuditService auditService
    ) {
        this.exportRepository = exportRepository;
        this.authService = authService;
        this.periodResolver = periodResolver;
        this.aggregationService = aggregationService;
        this.auditService = auditService;
    }

    @Transactional
    public AnalyticsDtos.ReportExportResponse createExport(
            AuthenticatedUser actor, UUID tenantId, String domain, LocalDate fromDate, LocalDate toDate, String timezone
    ) {
        authService.requireManager(actor, tenantId);
        String resolvedDomain = domain == null ? "OVERVIEW" : domain.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_DOMAINS.contains(resolvedDomain)) {
            throw new IllegalArgumentException("Unsupported export domain: " + domain);
        }
        var p = periodResolver.resolve(tenantId, fromDate, toDate, timezone);
        var overview = aggregationService.aggregateOverview(tenantId, p);

        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"domain", "metric", "value", "currency_or_note"});
        if ("OVERVIEW".equals(resolvedDomain) || "CRM".equals(resolvedDomain)) {
            rows.add(new String[]{"CRM", "total_customers", String.valueOf(overview.crm().totalCustomers()), ""});
            rows.add(new String[]{"CRM", "active_customers", String.valueOf(overview.crm().activeCustomers()), ""});
            rows.add(new String[]{"CRM", "total_leads", String.valueOf(overview.crm().totalLeads()), ""});
            rows.add(new String[]{"CRM", "won_leads", String.valueOf(overview.crm().wonLeads()), ""});
        }
        if ("OVERVIEW".equals(resolvedDomain) || "MESSAGING".equals(resolvedDomain)) {
            rows.add(new String[]{"MESSAGING", "total_conversations", String.valueOf(overview.messaging().totalConversations()), ""});
            rows.add(new String[]{"MESSAGING", "inbound_messages", String.valueOf(overview.messaging().inboundMessages()), ""});
            rows.add(new String[]{"MESSAGING", "outbound_messages", String.valueOf(overview.messaging().outboundMessages()), ""});
            rows.add(new String[]{"MESSAGING", "suppressed_contacts", String.valueOf(overview.messaging().suppressedContacts()), ""});
        }
        if ("OVERVIEW".equals(resolvedDomain) || "BOOKINGS".equals(resolvedDomain)) {
            rows.add(new String[]{"BOOKINGS", "total_bookings", String.valueOf(overview.bookings().totalBookings()), ""});
            rows.add(new String[]{"BOOKINGS", "confirmed_bookings", String.valueOf(overview.bookings().confirmedBookings()), ""});
            overview.bookings().confirmedValueMinorByCurrency().forEach((curr, val) ->
                    rows.add(new String[]{"BOOKINGS", "confirmed_value_minor", String.valueOf(val), curr}));
        }
        if ("OVERVIEW".equals(resolvedDomain) || "BROADCASTS".equals(resolvedDomain)) {
            rows.add(new String[]{"BROADCASTS", "total_campaigns", String.valueOf(overview.broadcasts().totalCampaigns()), ""});
            rows.add(new String[]{"BROADCASTS", "sent_messages", String.valueOf(overview.broadcasts().sentMessages()), ""});
            rows.add(new String[]{"BROADCASTS", "suppressed_recipients", String.valueOf(overview.broadcasts().suppressedRecipients()), ""});
        }
        if ("OVERVIEW".equals(resolvedDomain) || "ADS".equals(resolvedDomain)) {
            for (var r : overview.ads().byCurrency()) {
                rows.add(new String[]{"ADS", "spend_minor", String.valueOf(r.spendMinor()), r.currency()});
                rows.add(new String[]{"ADS", "attributed_leads", String.valueOf(r.attributedLeads()), r.currency()});
                rows.add(new String[]{"ADS", "confirmed_revenue_minor", String.valueOf(r.confirmedRevenueMinor()), r.currency()});
            }
        }
        if ("OVERVIEW".equals(resolvedDomain) || "AGENTS".equals(resolvedDomain)) {
            rows.add(new String[]{"AGENTS", "total_executions", String.valueOf(overview.agents().totalExecutions()), ""});
            rows.add(new String[]{"AGENTS", "pending_approvals", String.valueOf(overview.agents().pendingApprovals()), ""});
            rows.add(new String[]{"AGENTS", "tool_calls", String.valueOf(overview.agents().toolCalls()), ""});
        }

        StringBuilder csv = new StringBuilder();
        for (String[] row : rows) {
            for (int i = 0; i < row.length; i++) {
                if (i > 0) csv.append(',');
                csv.append(escapeCsvCell(row[i]));
            }
            csv.append('\n');
        }

        ReportExportEntity saved = exportRepository.save(new ReportExportEntity(
                UUID.randomUUID(), tenantId, actor.userId(), resolvedDomain, "CSV",
                p.fromInstant(), p.toInstant(), p.timezone(), "COMPLETED", rows.size() - 1, csv.toString(), Instant.now()
        ));
        auditService.record(tenantId, "USER", actor.userId().toString(), "REPORT_EXPORT_CREATED",
                "REPORT_EXPORT", saved.getId().toString(),
                Map.of("domain", resolvedDomain, "rowCount", saved.getRowCount()));
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public AnalyticsDtos.ReportExportResponse getExport(AuthenticatedUser actor, UUID tenantId, UUID exportId) {
        authService.requireManager(actor, tenantId);
        return toResponse(exportRepository.findByTenantIdAndId(tenantId, exportId)
                .orElseThrow(() -> new ResourceNotFoundException("Report export not found.")));
    }

    @Transactional(readOnly = true)
    public List<AnalyticsDtos.ReportExportResponse> listExports(AuthenticatedUser actor, UUID tenantId) {
        authService.requireManager(actor, tenantId);
        return exportRepository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream().map(this::toResponse).toList();
    }

    static String escapeCsvCell(String raw) {
        String s = raw == null ? "" : raw;
        if (!s.isEmpty() && "=+-@".indexOf(s.charAt(0)) >= 0) {
            s = "'" + s; // Neutralize spreadsheet formula injection.
        }
        if (s.contains(",") || s.contains("\"") || s.contains("\n")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    private AnalyticsDtos.ReportExportResponse toResponse(ReportExportEntity e) {
        return new AnalyticsDtos.ReportExportResponse(
                e.getId(), e.getDomain(), e.getFormat(), e.getPeriodFrom(), e.getPeriodTo(),
                e.getBusinessTimezone(), e.getStatus(), e.getRowCount(), e.getContentCsv(), e.getCreatedAt()
        );
    }
}
