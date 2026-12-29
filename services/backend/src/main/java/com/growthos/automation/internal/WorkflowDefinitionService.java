package com.growthos.automation.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.shared.audit.AuditService;
import com.growthos.shared.web.ResourceNotFoundException;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Deterministic workflow definition service.
 * Enforces strict trigger & action allowlists — zero arbitrary code or expression execution.
 */
@Service
public class WorkflowDefinitionService {

    public static final Set<String> ALLOWED_TRIGGERS = Set.of(
            "LEAD_CREATED",
            "LEAD_STATUS_CHANGED",
            "BOOKING_CREATED",
            "BOOKING_CONFIRMED",
            "BOOKING_CANCELLED",
            "CONSENT_WITHDRAWN"
    );

    public static final Set<String> ALLOWED_ACTIONS = Set.of(
            "CREATE_TASK",
            "RECORD_ACTIVITY",
            "PREPARE_MESSAGE",
            "REQUEST_APPROVAL",
            "SCHEDULE_NOTIFICATION"
    );

    private static final int MAX_ACTIONS_PER_WORKFLOW = 10;

    private final WorkflowDefinitionRepository definitionRepository;
    private final TenantAuthorizationService tenantAuth;
    private final AuditService auditService;

    WorkflowDefinitionService(
            WorkflowDefinitionRepository definitionRepository,
            TenantAuthorizationService tenantAuth,
            AuditService auditService
    ) {
        this.definitionRepository = definitionRepository;
        this.tenantAuth = tenantAuth;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<AutomationDtos.WorkflowResponse> list(AuthenticatedUser actor, UUID tenantId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        return definitionRepository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(this::toResponse).toList();
    }

    @Transactional
    public AutomationDtos.WorkflowResponse create(
            AuthenticatedUser actor, UUID tenantId, String name, String description,
            String triggerEvent, Map<String, Object> conditions,
            List<Map<String, Object>> actions, boolean enabled
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        String trigger = triggerEvent == null ? "" : triggerEvent.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_TRIGGERS.contains(trigger)) {
            throw new IllegalArgumentException("Unsupported workflow trigger: " + triggerEvent);
        }
        List<Map<String, Object>> validatedActions = validateActions(actions);
        Map<String, Object> sanitizedConditions = sanitizeConditions(conditions);

        WorkflowDefinitionEntity saved = definitionRepository.save(new WorkflowDefinitionEntity(
                UUID.randomUUID(), tenantId, name.trim(),
                (description == null || description.isBlank()) ? null : description.trim(),
                trigger, sanitizedConditions, validatedActions, enabled, actor.userId(), Instant.now()
        ));
        auditService.record(tenantId, "USER", actor.userId().toString(), "WORKFLOW_CREATED",
                "WORKFLOW_DEFINITION", saved.getId().toString(),
                Map.of("name", saved.getName(), "triggerEvent", trigger, "actionCount", validatedActions.size()));
        return toResponse(saved);
    }

    @Transactional
    public AutomationDtos.WorkflowResponse toggle(AuthenticatedUser actor, UUID tenantId, UUID workflowId, boolean enabled) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        WorkflowDefinitionEntity entity = definitionRepository.findByTenantIdAndId(tenantId, workflowId)
                .orElseThrow(() -> new ResourceNotFoundException("Workflow definition not found."));
        entity.setEnabled(enabled, Instant.now());
        definitionRepository.save(entity);
        auditService.record(tenantId, "USER", actor.userId().toString(),
                enabled ? "WORKFLOW_ENABLED" : "WORKFLOW_DISABLED",
                "WORKFLOW_DEFINITION", workflowId.toString(), Map.of("enabled", enabled));
        return toResponse(entity);
    }

    private List<Map<String, Object>> validateActions(List<Map<String, Object>> actions) {
        if (actions == null || actions.isEmpty()) {
            throw new IllegalArgumentException("At least one deterministic workflow action is required.");
        }
        if (actions.size() > MAX_ACTIONS_PER_WORKFLOW) {
            throw new IllegalArgumentException("Workflow cannot exceed " + MAX_ACTIONS_PER_WORKFLOW + " actions.");
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> raw : actions) {
            Object typeObj = raw.get("type");
            String type = typeObj == null ? "" : String.valueOf(typeObj).trim().toUpperCase(Locale.ROOT);
            if (!ALLOWED_ACTIONS.contains(type)) {
                throw new IllegalArgumentException("Unsupported workflow action type: " + typeObj);
            }
            Map<String, Object> clean = new LinkedHashMap<>();
            clean.put("type", type);
            for (Map.Entry<String, Object> e : raw.entrySet()) {
                if ("type".equals(e.getKey()) || e.getValue() == null) continue;
                String k = e.getKey().trim();
                if (k.length() <= 64) {
                    clean.put(k, String.valueOf(e.getValue()).trim());
                }
            }
            out.add(clean);
        }
        return out;
    }

    private Map<String, Object> sanitizeConditions(Map<String, Object> conditions) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (conditions == null) return out;
        for (Map.Entry<String, Object> e : conditions.entrySet()) {
            if (e.getKey() == null || e.getValue() == null) continue;
            String k = e.getKey().trim();
            if (k.length() <= 64) {
                out.put(k, String.valueOf(e.getValue()).trim());
            }
        }
        return out;
    }

    private AutomationDtos.WorkflowResponse toResponse(WorkflowDefinitionEntity w) {
        return new AutomationDtos.WorkflowResponse(
                w.getId(), w.getName(), w.getDescription(), w.getTriggerEvent(),
                w.getConditionsJson(), w.getActionsJson(), w.isEnabled(), w.getCreatedAt()
        );
    }
}
