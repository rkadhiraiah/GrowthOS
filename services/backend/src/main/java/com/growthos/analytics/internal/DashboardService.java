package com.growthos.analytics.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.shared.audit.AuditService;
import com.growthos.shared.web.ConflictException;
import com.growthos.shared.web.ResourceNotFoundException;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class DashboardService {

    private static final Set<String> ALLOWED_VISIBILITY = Set.of("PRIVATE", "ROLE_BASED", "TENANT_SHARED");

    private final DashboardRepository dashboardRepository;
    private final DashboardWidgetRepository widgetRepository;
    private final DashboardTemplateService templateService;
    private final DashboardLayoutValidator validator;
    private final AnalyticsAuthorizationService authService;
    private final AuditService auditService;

    DashboardService(
            DashboardRepository dashboardRepository,
            DashboardWidgetRepository widgetRepository,
            DashboardTemplateService templateService,
            DashboardLayoutValidator validator,
            AnalyticsAuthorizationService authService,
            AuditService auditService
    ) {
        this.dashboardRepository = dashboardRepository;
        this.widgetRepository = widgetRepository;
        this.templateService = templateService;
        this.validator = validator;
        this.authService = authService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<AnalyticsDtos.DashboardResponse> listDashboards(AuthenticatedUser actor, UUID tenantId) {
        TenantAuthorizationService.MemberAccess member = authService.requireViewer(actor, tenantId);
        return dashboardRepository.findByTenantIdAndArchivedAtIsNullOrderByCreatedAtDesc(tenantId).stream()
                .filter(d -> authService.canViewDashboard(member, d))
                .map(d -> toResponse(d, member))
                .toList();
    }

    @Transactional(readOnly = true)
    public AnalyticsDtos.DashboardResponse getDashboard(AuthenticatedUser actor, UUID tenantId, UUID dashboardId) {
        TenantAuthorizationService.MemberAccess member = authService.requireViewer(actor, tenantId);
        DashboardEntity d = requireDashboard(tenantId, dashboardId);
        if (!authService.canViewDashboard(member, d)) {
            throw new AccessDeniedException("You do not have access to this dashboard.");
        }
        return toResponse(d, member);
    }

    @Transactional
    public AnalyticsDtos.DashboardResponse createDashboard(
            AuthenticatedUser actor, UUID tenantId, String name, String description,
            String templateKey, String visibility, List<String> allowedRoles, Boolean isDefault
    ) {
        TenantAuthorizationService.MemberAccess member = authService.requireViewer(actor, tenantId);
        String vis = validateVisibility(visibility);
        if (!"PRIVATE".equals(vis) && !member.manager()) {
            throw new AccessDeniedException("Only managers or owners can create shared dashboards.");
        }

        Instant now = Instant.now();
        boolean makeDefault = Boolean.TRUE.equals(isDefault);
        if (makeDefault) {
            clearExistingDefault(tenantId, actor.userId(), now);
        }

        String resolvedTemplateKey = (templateKey == null || templateKey.isBlank()) ? null : templateKey.trim().toUpperCase();
        DashboardTemplateEntity template = resolvedTemplateKey == null ? null : templateService.requireByKey(resolvedTemplateKey);

        DashboardEntity saved = dashboardRepository.save(new DashboardEntity(
                UUID.randomUUID(), tenantId, actor.userId(), resolvedTemplateKey,
                name.trim(), blankToNull(description), vis,
                allowedRoles == null ? List.of() : allowedRoles, makeDefault, now
        ));

        if (template != null) {
            int order = 0;
            for (Map<String, Object> item : template.getLayoutJson()) {
                widgetRepository.save(new DashboardWidgetEntity(
                        UUID.randomUUID(), tenantId, saved.getId(),
                        validator.validateWidgetType(String.valueOf(item.get("widgetType"))),
                        String.valueOf(item.get("title")),
                        validator.validateMetricKey(String.valueOf(item.get("metricKey"))),
                        order++,
                        validator.validateColSpan(toInt(item.get("colSpan"), 6)),
                        validator.validateRowSpan(toInt(item.get("rowSpan"), 1)),
                        true, Map.of(), List.of(), now
                ));
            }
        }

        auditService.record(tenantId, "USER", actor.userId().toString(), "DASHBOARD_CREATED",
                "DASHBOARD", saved.getId().toString(),
                Map.of("name", saved.getName(), "visibility", vis, "templateKey", resolvedTemplateKey == null ? "" : resolvedTemplateKey));
        return toResponse(saved, member);
    }

    @Transactional
    public AnalyticsDtos.DashboardResponse updateDashboard(
            AuthenticatedUser actor, UUID tenantId, UUID dashboardId,
            String name, String description, String visibility, List<String> allowedRoles,
            Boolean isDefault, Long expectedVersion
    ) {
        TenantAuthorizationService.MemberAccess member = authService.requireViewer(actor, tenantId);
        DashboardEntity d = requireDashboard(tenantId, dashboardId);
        requireEditPermission(member, d);

        if (expectedVersion != null && d.getVersion() != expectedVersion) {
            throw new ConflictException("Dashboard was modified concurrently; please reload and try again.");
        }

        Instant now = Instant.now();
        String vis = visibility == null ? null : validateVisibility(visibility);
        if (Boolean.TRUE.equals(isDefault)) {
            clearExistingDefault(tenantId, actor.userId(), now);
        }
        d.update(name == null ? null : name.trim(), description, vis, allowedRoles, isDefault, now);
        dashboardRepository.saveAndFlush(d);

        auditService.record(tenantId, "USER", actor.userId().toString(), "DASHBOARD_UPDATED",
                "DASHBOARD", dashboardId.toString(), Map.of("version", d.getVersion()));
        return toResponse(d, member);
    }

    @Transactional
    public AnalyticsDtos.WidgetResponse addWidget(
            AuthenticatedUser actor, UUID tenantId, UUID dashboardId,
            String widgetType, String title, String metricKey,
            Integer positionOrder, Integer colSpan, Integer rowSpan,
            Map<String, Object> configJson, List<String> allowedRoles
    ) {
        TenantAuthorizationService.MemberAccess member = authService.requireViewer(actor, tenantId);
        DashboardEntity d = requireDashboard(tenantId, dashboardId);
        requireEditPermission(member, d);

        int nextOrder = positionOrder != null ? positionOrder
                : widgetRepository.findByTenantIdAndDashboardIdOrderByPositionOrderAsc(tenantId, dashboardId).size();

        DashboardWidgetEntity saved = widgetRepository.save(new DashboardWidgetEntity(
                UUID.randomUUID(), tenantId, dashboardId,
                validator.validateWidgetType(widgetType),
                title.trim(),
                validator.validateMetricKey(metricKey),
                nextOrder,
                validator.validateColSpan(colSpan),
                validator.validateRowSpan(rowSpan),
                true,
                validator.validateConfig(configJson),
                allowedRoles == null ? List.of() : allowedRoles,
                Instant.now()
        ));
        auditService.record(tenantId, "USER", actor.userId().toString(), "DASHBOARD_WIDGET_ADDED",
                "DASHBOARD_WIDGET", saved.getId().toString(),
                Map.of("dashboardId", dashboardId.toString(), "metricKey", saved.getMetricKey()));
        return toWidgetResponse(saved);
    }

    @Transactional
    public AnalyticsDtos.WidgetResponse updateWidget(
            AuthenticatedUser actor, UUID tenantId, UUID dashboardId, UUID widgetId,
            String title, String metricKey, Integer positionOrder, Integer colSpan, Integer rowSpan,
            Boolean visible, Map<String, Object> configJson, List<String> allowedRoles
    ) {
        TenantAuthorizationService.MemberAccess member = authService.requireViewer(actor, tenantId);
        DashboardEntity d = requireDashboard(tenantId, dashboardId);
        requireEditPermission(member, d);

        DashboardWidgetEntity w = widgetRepository.findByTenantIdAndDashboardIdAndId(tenantId, dashboardId, widgetId)
                .orElseThrow(() -> new ResourceNotFoundException("Dashboard widget not found."));

        w.update(
                title == null ? null : title.trim(),
                metricKey == null ? null : validator.validateMetricKey(metricKey),
                positionOrder,
                colSpan == null ? null : validator.validateColSpan(colSpan),
                rowSpan == null ? null : validator.validateRowSpan(rowSpan),
                visible,
                configJson == null ? null : validator.validateConfig(configJson),
                allowedRoles,
                Instant.now()
        );
        widgetRepository.save(w);
        auditService.record(tenantId, "USER", actor.userId().toString(), "DASHBOARD_WIDGET_UPDATED",
                "DASHBOARD_WIDGET", widgetId.toString(), Map.of("dashboardId", dashboardId.toString()));
        return toWidgetResponse(w);
    }

    @Transactional
    public void deleteWidget(AuthenticatedUser actor, UUID tenantId, UUID dashboardId, UUID widgetId) {
        TenantAuthorizationService.MemberAccess member = authService.requireViewer(actor, tenantId);
        DashboardEntity d = requireDashboard(tenantId, dashboardId);
        requireEditPermission(member, d);

        DashboardWidgetEntity w = widgetRepository.findByTenantIdAndDashboardIdAndId(tenantId, dashboardId, widgetId)
                .orElseThrow(() -> new ResourceNotFoundException("Dashboard widget not found."));
        widgetRepository.delete(w);
        auditService.record(tenantId, "USER", actor.userId().toString(), "DASHBOARD_WIDGET_DELETED",
                "DASHBOARD_WIDGET", widgetId.toString(), Map.of("dashboardId", dashboardId.toString()));
    }

    private DashboardEntity requireDashboard(UUID tenantId, UUID dashboardId) {
        return dashboardRepository.findByTenantIdAndIdAndArchivedAtIsNull(tenantId, dashboardId)
                .orElseThrow(() -> new ResourceNotFoundException("Dashboard not found."));
    }

    private void requireEditPermission(TenantAuthorizationService.MemberAccess member, DashboardEntity d) {
        if (!d.getOwnerUserId().equals(member.userId()) && !member.manager()) {
            throw new AccessDeniedException("Only the dashboard owner or a manager can modify this dashboard.");
        }
    }

    private void clearExistingDefault(UUID tenantId, UUID ownerUserId, Instant now) {
        for (DashboardEntity prev : dashboardRepository.findByTenantIdAndOwnerUserIdAndIsDefaultTrueAndArchivedAtIsNull(tenantId, ownerUserId)) {
            prev.setDefault(false, now);
            dashboardRepository.save(prev);
        }
        dashboardRepository.flush();
    }

    private String validateVisibility(String raw) {
        String v = (raw == null || raw.isBlank()) ? "TENANT_SHARED" : raw.trim().toUpperCase();
        if (!ALLOWED_VISIBILITY.contains(v)) {
            throw new IllegalArgumentException("Unsupported dashboard visibility: " + raw);
        }
        return v;
    }

    private AnalyticsDtos.DashboardResponse toResponse(DashboardEntity d, TenantAuthorizationService.MemberAccess member) {
        List<AnalyticsDtos.WidgetResponse> widgets = widgetRepository
                .findByTenantIdAndDashboardIdOrderByPositionOrderAsc(d.getTenantId(), d.getId()).stream()
                .filter(w -> authService.canViewWidget(member, w))
                .map(this::toWidgetResponse)
                .toList();
        return new AnalyticsDtos.DashboardResponse(
                d.getId(), d.getOwnerUserId(), d.getTemplateKey(), d.getName(), d.getDescription(),
                d.getVisibility(), d.getAllowedRolesJson(), d.isDefault(), d.getVersion(),
                d.getCreatedAt(), d.getUpdatedAt(), widgets
        );
    }

    private AnalyticsDtos.WidgetResponse toWidgetResponse(DashboardWidgetEntity w) {
        return new AnalyticsDtos.WidgetResponse(
                w.getId(), w.getDashboardId(), w.getWidgetType(), w.getTitle(), w.getMetricKey(),
                w.getPositionOrder(), w.getColSpan(), w.getRowSpan(), w.isVisible(),
                w.getConfigJson(), w.getAllowedRolesJson()
        );
    }

    private int toInt(Object val, int fallback) {
        if (val instanceof Number n) return n.intValue();
        try { return val == null ? fallback : Integer.parseInt(String.valueOf(val)); } catch (Exception ex) { return fallback; }
    }

    private String blankToNull(String v) { return (v == null || v.isBlank()) ? null : v.trim(); }
}
