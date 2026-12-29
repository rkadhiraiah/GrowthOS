package com.growthos.analytics.api;

import com.growthos.analytics.internal.AnalyticsDtos;
import com.growthos.analytics.internal.DashboardService;
import com.growthos.analytics.internal.DashboardTemplateService;
import com.growthos.analytics.internal.WidgetRegistry;
import com.growthos.identity.api.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/dashboards")
public class DashboardController {

    private final DashboardTemplateService templateService;
    private final DashboardService dashboardService;
    private final WidgetRegistry widgetRegistry;

    public DashboardController(
            DashboardTemplateService templateService,
            DashboardService dashboardService,
            WidgetRegistry widgetRegistry
    ) {
        this.templateService = templateService;
        this.dashboardService = dashboardService;
        this.widgetRegistry = widgetRegistry;
    }

    @GetMapping("/templates")
    public List<AnalyticsDtos.TemplateResponse> templates() {
        return templateService.listAll();
    }

    @GetMapping("/widgets/catalog")
    public List<AnalyticsDtos.WidgetDefinition> widgetCatalog() {
        return widgetRegistry.catalog();
    }

    @GetMapping
    public List<AnalyticsDtos.DashboardResponse> list(Authentication auth, @PathVariable UUID tenantId) {
        return dashboardService.listDashboards(user(auth), tenantId);
    }

    @PostMapping
    public ResponseEntity<AnalyticsDtos.DashboardResponse> create(
            Authentication auth, @PathVariable UUID tenantId, @Valid @RequestBody CreateDashboardRequest req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(dashboardService.createDashboard(
                user(auth), tenantId, req.name(), req.description(),
                req.templateKey(), req.visibility(), req.allowedRoles(), req.isDefault()
        ));
    }

    @GetMapping("/{dashboardId}")
    public AnalyticsDtos.DashboardResponse get(Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID dashboardId) {
        return dashboardService.getDashboard(user(auth), tenantId, dashboardId);
    }

    @PatchMapping("/{dashboardId}")
    public AnalyticsDtos.DashboardResponse update(
            Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID dashboardId,
            @RequestBody UpdateDashboardRequest req
    ) {
        return dashboardService.updateDashboard(
                user(auth), tenantId, dashboardId, req.name(), req.description(),
                req.visibility(), req.allowedRoles(), req.isDefault(), req.version()
        );
    }

    @PostMapping("/{dashboardId}/widgets")
    public ResponseEntity<AnalyticsDtos.WidgetResponse> addWidget(
            Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID dashboardId,
            @Valid @RequestBody AddWidgetRequest req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(dashboardService.addWidget(
                user(auth), tenantId, dashboardId, req.widgetType(), req.title(), req.metricKey(),
                req.positionOrder(), req.colSpan(), req.rowSpan(), req.configJson(), req.allowedRoles()
        ));
    }

    @PatchMapping("/{dashboardId}/widgets/{widgetId}")
    public AnalyticsDtos.WidgetResponse updateWidget(
            Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID dashboardId,
            @PathVariable UUID widgetId, @RequestBody UpdateWidgetRequest req
    ) {
        return dashboardService.updateWidget(
                user(auth), tenantId, dashboardId, widgetId, req.title(), req.metricKey(),
                req.positionOrder(), req.colSpan(), req.rowSpan(), req.visible(),
                req.configJson(), req.allowedRoles()
        );
    }

    @DeleteMapping("/{dashboardId}/widgets/{widgetId}")
    public ResponseEntity<Void> deleteWidget(
            Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID dashboardId, @PathVariable UUID widgetId
    ) {
        dashboardService.deleteWidget(user(auth), tenantId, dashboardId, widgetId);
        return ResponseEntity.noContent().build();
    }

    private AuthenticatedUser user(Authentication auth) { return (AuthenticatedUser) auth.getPrincipal(); }

    public record CreateDashboardRequest(
            @NotBlank @Size(max = 160) String name,
            @Size(max = 400) String description,
            String templateKey,
            String visibility,
            List<String> allowedRoles,
            Boolean isDefault
    ) {}

    public record UpdateDashboardRequest(
            @Size(max = 160) String name,
            @Size(max = 400) String description,
            String visibility,
            List<String> allowedRoles,
            Boolean isDefault,
            Long version
    ) {}

    public record AddWidgetRequest(
            @NotBlank String widgetType,
            @NotBlank @Size(max = 120) String title,
            @NotBlank String metricKey,
            Integer positionOrder,
            Integer colSpan,
            Integer rowSpan,
            Map<String, Object> configJson,
            List<String> allowedRoles
    ) {}

    public record UpdateWidgetRequest(
            @Size(max = 120) String title,
            String metricKey,
            Integer positionOrder,
            Integer colSpan,
            Integer rowSpan,
            Boolean visible,
            Map<String, Object> configJson,
            List<String> allowedRoles
    ) {}
}
