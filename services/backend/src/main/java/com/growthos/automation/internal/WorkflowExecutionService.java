package com.growthos.automation.internal;

import com.growthos.booking.api.BookingEvents;
import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.messaging.api.WhatsAppEvents;
import com.growthos.shared.audit.AuditService;
import com.growthos.shared.web.ResourceNotFoundException;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Deterministic workflow executor listening to post-commit domain events.
 * Zero arbitrary code execution; external sending always requires consent & human approval.
 */
@Service
public class WorkflowExecutionService {

    private final WorkflowDefinitionRepository definitionRepository;
    private final WorkflowExecutionRepository executionRepository;
    private final WorkflowStepRepository stepRepository;
    private final TenantAuthorizationService tenantAuth;
    private final AuditService auditService;

    WorkflowExecutionService(
            WorkflowDefinitionRepository definitionRepository,
            WorkflowExecutionRepository executionRepository,
            WorkflowStepRepository stepRepository,
            TenantAuthorizationService tenantAuth,
            AuditService auditService
    ) {
        this.definitionRepository = definitionRepository;
        this.executionRepository = executionRepository;
        this.stepRepository = stepRepository;
        this.tenantAuth = tenantAuth;
        this.auditService = auditService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onBookingCreated(BookingEvents.BookingCreated event) {
        executeForTrigger(event.tenantId(), "BOOKING_CREATED", event.bookingRef(),
                Map.of("serviceName", event.serviceName(), "customerId", event.customerId().toString()));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onBookingConfirmed(BookingEvents.BookingConfirmed event) {
        executeForTrigger(event.tenantId(), "BOOKING_CONFIRMED", event.bookingRef(),
                Map.of("serviceName", event.serviceName(), "customerId", event.customerId().toString()));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onBookingCancelled(BookingEvents.BookingCancelled event) {
        executeForTrigger(event.tenantId(), "BOOKING_CANCELLED", event.bookingRef(),
                Map.of("serviceName", event.serviceName(), "customerId", event.customerId().toString()));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onConsentWithdrawn(WhatsAppEvents.ConsentWithdrawn event) {
        executeForTrigger(event.tenantId(), "CONSENT_WITHDRAWN", event.customerId().toString(),
                Map.of("channel", event.channel(), "category", event.category(), "source", event.source()));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onLeadCaptured(WhatsAppEvents.LeadCaptured event) {
        executeForTrigger(event.tenantId(), "LEAD_CREATED", event.leadId().toString(),
                Map.of("customerId", event.customerId().toString(), "source", event.source()));
    }

    @Transactional
    public AutomationDtos.WorkflowExecutionResponse triggerManual(
            AuthenticatedUser actor, UUID tenantId, UUID workflowId, String sourceRef, Map<String, Object> payload
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        WorkflowDefinitionEntity wf = definitionRepository.findByTenantIdAndId(tenantId, workflowId)
                .orElseThrow(() -> new ResourceNotFoundException("Workflow definition not found."));
        WorkflowExecutionEntity exec = runWorkflow(wf, sourceRef == null ? "manual:" + actor.userId() : sourceRef,
                payload == null ? Map.of() : payload, actor.userId().toString());
        return toExecutionResponse(exec);
    }

    @Transactional
    public int executeForTrigger(UUID tenantId, String triggerEvent, String sourceRef, Map<String, Object> payload) {
        List<WorkflowDefinitionEntity> matches = definitionRepository.findByTenantIdAndTriggerEventAndEnabledTrue(tenantId, triggerEvent);
        int ran = 0;
        for (WorkflowDefinitionEntity wf : matches) {
            if (conditionsMatch(wf.getConditionsJson(), payload)) {
                runWorkflow(wf, sourceRef, payload, "event-bus");
                ran++;
            }
        }
        return ran;
    }

    @Transactional(readOnly = true)
    public List<AutomationDtos.WorkflowExecutionResponse> listExecutions(AuthenticatedUser actor, UUID tenantId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        return executionRepository.findByTenantIdOrderByStartedAtDesc(tenantId).stream()
                .map(this::toExecutionResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<AutomationDtos.WorkflowStepResponse> listSteps(AuthenticatedUser actor, UUID tenantId, UUID executionId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        return stepRepository.findByTenantIdAndExecutionIdOrderByStepIndexAsc(tenantId, executionId).stream()
                .map(s -> new AutomationDtos.WorkflowStepResponse(
                        s.getId(), s.getExecutionId(), s.getStepIndex(), s.getActionType(),
                        s.getStatus(), s.getDetailsJson(), s.getErrorMessage(), s.getExecutedAt()
                )).toList();
    }

    private WorkflowExecutionEntity runWorkflow(
            WorkflowDefinitionEntity wf, String sourceRef, Map<String, Object> payload, String actorId
    ) {
        Instant now = Instant.now();
        WorkflowExecutionEntity execution = executionRepository.save(new WorkflowExecutionEntity(
                UUID.randomUUID(), wf.getTenantId(), wf.getId(), wf.getTriggerEvent(), sourceRef, now
        ));

        int index = 0;
        boolean anyFailed = false;
        for (Map<String, Object> action : wf.getActionsJson()) {
            String actionType = String.valueOf(action.get("type"));
            if (!WorkflowDefinitionService.ALLOWED_ACTIONS.contains(actionType)) {
                anyFailed = true;
                stepRepository.save(new WorkflowStepEntity(
                        UUID.randomUUID(), wf.getTenantId(), execution.getId(), index++, actionType,
                        "FAILED", Map.of(), "Blocked unsupported action type.", Instant.now()
                ));
                continue;
            }
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("triggerEvent", wf.getTriggerEvent());
            details.put("sourceRef", sourceRef == null ? "" : sourceRef);
            details.put("note", action.getOrDefault("note", "Executed deterministically (no live send bypass)."));
            if ("PREPARE_MESSAGE".equals(actionType) || "REQUEST_APPROVAL".equals(actionType)) {
                details.put("requiresHumanApproval", true);
            }
            if (payload != null) {
                for (Map.Entry<String, Object> e : payload.entrySet()) {
                    details.put(e.getKey(), String.valueOf(e.getValue()));
                }
            }
            stepRepository.save(new WorkflowStepEntity(
                    UUID.randomUUID(), wf.getTenantId(), execution.getId(), index++, actionType,
                    "COMPLETED", details, null, Instant.now()
            ));
        }

        String finalStatus = anyFailed ? "FAILED" : "SUCCEEDED";
        String summary = index + " deterministic step(s) executed for " + wf.getTriggerEvent();
        execution.finish(finalStatus, summary, Instant.now());
        executionRepository.save(execution);

        auditService.record(wf.getTenantId(), "SYSTEM", actorId, "WORKFLOW_EXECUTED",
                "WORKFLOW_EXECUTION", execution.getId().toString(),
                Map.of("workflowId", wf.getId().toString(), "triggerEvent", wf.getTriggerEvent(), "status", finalStatus));
        return execution;
    }

    private boolean conditionsMatch(Map<String, Object> conditions, Map<String, Object> payload) {
        if (conditions == null || conditions.isEmpty()) return true;
        if (payload == null) return false;
        for (Map.Entry<String, Object> c : conditions.entrySet()) {
            Object actual = payload.get(c.getKey());
            if (actual == null || !String.valueOf(actual).equalsIgnoreCase(String.valueOf(c.getValue()))) {
                return false;
            }
        }
        return true;
    }

    private AutomationDtos.WorkflowExecutionResponse toExecutionResponse(WorkflowExecutionEntity e) {
        return new AutomationDtos.WorkflowExecutionResponse(
                e.getId(), e.getWorkflowId(), e.getTriggerEvent(), e.getSourceRef(),
                e.getStatus(), e.getSummary(), e.getStartedAt(), e.getCompletedAt()
        );
    }
}
