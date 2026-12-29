package com.growthos.analytics.api;

import com.growthos.ads.api.AdsAnalyticsPort;
import com.growthos.agent.api.AgentAnalyticsPort;
import com.growthos.analytics.internal.AnalyticsDtos;
import com.growthos.analytics.internal.AnalyticsQueryService;
import com.growthos.analytics.internal.ReportExportService;
import com.growthos.booking.api.BookingAnalyticsPort;
import com.growthos.campaign.api.BroadcastAnalyticsPort;
import com.growthos.crm.api.CrmAnalyticsPort;
import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.messaging.api.MessagingAnalyticsPort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}")
public class AnalyticsController {

    private final AnalyticsQueryService queryService;
    private final ReportExportService exportService;

    public AnalyticsController(AnalyticsQueryService queryService, ReportExportService exportService) {
        this.queryService = queryService;
        this.exportService = exportService;
    }

    @GetMapping("/analytics/overview")
    public AnalyticsDtos.OverviewResponse overview(
            Authentication auth, @PathVariable UUID tenantId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String timezone
    ) {
        return queryService.overview(user(auth), tenantId, fromDate, toDate, timezone);
    }

    @GetMapping("/analytics/crm")
    public AnalyticsDtos.DomainEnvelope<CrmAnalyticsPort.CrmMetrics> crm(
            Authentication auth, @PathVariable UUID tenantId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String timezone
    ) {
        return queryService.crm(user(auth), tenantId, fromDate, toDate, timezone);
    }

    @GetMapping("/analytics/messaging")
    public AnalyticsDtos.DomainEnvelope<MessagingAnalyticsPort.MessagingMetrics> messaging(
            Authentication auth, @PathVariable UUID tenantId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String timezone
    ) {
        return queryService.messaging(user(auth), tenantId, fromDate, toDate, timezone);
    }

    @GetMapping("/analytics/bookings")
    public AnalyticsDtos.DomainEnvelope<BookingAnalyticsPort.BookingMetrics> bookings(
            Authentication auth, @PathVariable UUID tenantId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String timezone
    ) {
        return queryService.bookings(user(auth), tenantId, fromDate, toDate, timezone);
    }

    @GetMapping("/analytics/broadcasts")
    public AnalyticsDtos.DomainEnvelope<BroadcastAnalyticsPort.BroadcastMetrics> broadcasts(
            Authentication auth, @PathVariable UUID tenantId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String timezone
    ) {
        return queryService.broadcasts(user(auth), tenantId, fromDate, toDate, timezone);
    }

    @GetMapping("/analytics/ads")
    public AnalyticsDtos.DomainEnvelope<AdsAnalyticsPort.AdsMetrics> ads(
            Authentication auth, @PathVariable UUID tenantId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String timezone
    ) {
        return queryService.ads(user(auth), tenantId, fromDate, toDate, timezone);
    }

    @GetMapping("/analytics/agents")
    public AnalyticsDtos.DomainEnvelope<AgentAnalyticsPort.AgentMetrics> agents(
            Authentication auth, @PathVariable UUID tenantId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String timezone
    ) {
        return queryService.agents(user(auth), tenantId, fromDate, toDate, timezone);
    }

    @PostMapping("/reports/exports")
    public ResponseEntity<AnalyticsDtos.ReportExportResponse> createExport(
            Authentication auth, @PathVariable UUID tenantId, @RequestBody(required = false) ExportRequest req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(exportService.createExport(
                user(auth), tenantId,
                req == null ? "OVERVIEW" : req.domain(),
                req == null ? null : req.fromDate(),
                req == null ? null : req.toDate(),
                req == null ? null : req.timezone()
        ));
    }

    @GetMapping("/reports/exports")
    public List<AnalyticsDtos.ReportExportResponse> listExports(Authentication auth, @PathVariable UUID tenantId) {
        return exportService.listExports(user(auth), tenantId);
    }

    @GetMapping("/reports/exports/{exportId}")
    public AnalyticsDtos.ReportExportResponse getExport(Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID exportId) {
        return exportService.getExport(user(auth), tenantId, exportId);
    }

    private AuthenticatedUser user(Authentication auth) { return (AuthenticatedUser) auth.getPrincipal(); }

    public record ExportRequest(String domain, LocalDate fromDate, LocalDate toDate, String timezone) {}
}
