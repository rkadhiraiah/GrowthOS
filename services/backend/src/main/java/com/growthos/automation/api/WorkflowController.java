package com.growthos.automation.api;

import com.growthos.automation.internal.AutomationDtos;
import com.growthos.automation.internal.WorkflowDefinitionService;
import com.growthos.automation.internal.WorkflowExecutionService;
import com.growthos.identity.api.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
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
@RequestMapping("/api/v1/tenants/{tenantId}")
public class WorkflowController {

    private final WorkflowDefinitionService definitionService;
    private final WorkflowExecutionService executionService;

    public WorkflowController(
            WorkflowDefinitionService definitionService,
            WorkflowExecutionService executionService
    ) {
        this.definitionService = definitionService;
        this.executionService = executionService;
    }

    @PostMapping("/workflows")
    public ResponseEntity<AutomationDtos.WorkflowResponse> create(
            Authentication auth, @PathVariable UUID tenantId, @Valid @RequestBody CreateWorkflowRequest req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(definitionService.create(
                currentUser(auth), tenantId, req.name(), req.description(),
                req.triggerEvent(), req.conditions(), req.actions(),
                req.enabled() == null || req.enabled()
        ));
    }

    @GetMapping("/workflows")
    public List<AutomationDtos.WorkflowResponse> list(Authentication auth, @PathVariable UUID tenantId) {
        return definitionService.list(currentUser(auth), tenantId);
    }

    @PatchMapping("/workflows/{workflowId}/toggle")
    public AutomationDtos.WorkflowResponse toggle(
            Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID workflowId,
            @RequestBody ToggleRequest req
    ) {
        return definitionService.toggle(currentUser(auth), tenantId, workflowId, req.enabled());
    }

    @PostMapping("/workflows/{workflowId}/trigger")
    public AutomationDtos.WorkflowExecutionResponse trigger(
            Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID workflowId,
            @RequestBody(required = false) TriggerRequest req
    ) {
        return executionService.triggerManual(
                currentUser(auth), tenantId, workflowId,
                req == null ? null : req.sourceRef(),
                req == null ? Map.of() : req.payload()
        );
    }

    @GetMapping("/workflow-executions")
    public List<AutomationDtos.WorkflowExecutionResponse> listExecutions(Authentication auth, @PathVariable UUID tenantId) {
        return executionService.listExecutions(currentUser(auth), tenantId);
    }

    @GetMapping("/workflow-executions/{executionId}/steps")
    public List<AutomationDtos.WorkflowStepResponse> listSteps(
            Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID executionId
    ) {
        return executionService.listSteps(currentUser(auth), tenantId, executionId);
    }

    private AuthenticatedUser currentUser(Authentication auth) {
        return (AuthenticatedUser) auth.getPrincipal();
    }

    public record CreateWorkflowRequest(
            @NotBlank @Size(max = 160) String name,
            @Size(max = 400) String description,
            @NotBlank String triggerEvent,
            Map<String, Object> conditions,
            @NotEmpty List<Map<String, Object>> actions,
            Boolean enabled
    ) {}

    public record ToggleRequest(boolean enabled) {}

    public record TriggerRequest(String sourceRef, Map<String, Object> payload) {}
}
