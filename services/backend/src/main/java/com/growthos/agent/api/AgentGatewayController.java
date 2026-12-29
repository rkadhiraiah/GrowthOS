package com.growthos.agent.api;

import com.growthos.agent.internal.AgentDtos;
import com.growthos.agent.internal.AgentEvaluationService;
import com.growthos.agent.internal.AgentExecutionService;
import com.growthos.agent.internal.AgentGateway;
import com.growthos.agent.internal.AgentMemoryService;
import com.growthos.agent.internal.AgentRegistry;
import com.growthos.agent.internal.ApprovalService;
import com.growthos.agent.internal.ToolRegistry;
import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.shared.web.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}")
public class AgentGatewayController {

    private final AgentRegistry agentRegistry;
    private final ToolRegistry toolRegistry;
    private final AgentGateway agentGateway;
    private final AgentExecutionService executionService;
    private final ApprovalService approvalService;
    private final AgentMemoryService memoryService;
    private final AgentEvaluationService evaluationService;

    public AgentGatewayController(
            AgentRegistry agentRegistry,
            ToolRegistry toolRegistry,
            AgentGateway agentGateway,
            AgentExecutionService executionService,
            ApprovalService approvalService,
            AgentMemoryService memoryService,
            AgentEvaluationService evaluationService
    ) {
        this.agentRegistry = agentRegistry;
        this.toolRegistry = toolRegistry;
        this.agentGateway = agentGateway;
        this.executionService = executionService;
        this.approvalService = approvalService;
        this.memoryService = memoryService;
        this.evaluationService = evaluationService;
    }

    @GetMapping("/agents")
    public List<AgentDtos.AgentDefinitionResponse> listAgents(Authentication auth, @PathVariable UUID tenantId) {
        return agentRegistry.listAgents(currentUser(auth), tenantId);
    }

    @PatchMapping("/agents/{agentId}")
    public AgentDtos.AgentDefinitionResponse updateAgent(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID agentId,
            @RequestBody UpdateAgentRequest request
    ) {
        return agentRegistry.updateAgent(
                currentUser(auth), tenantId, agentId, request.enabled(),
                request.autonomyLevel(), request.modelProvider(), request.allowedTools(),
                request.maxToolCalls(), request.maxTokensPerRun(), request.requireApprovalWrites()
        );
    }

    @GetMapping("/agent-tools")
    public List<AgentDtos.ToolDescriptorResponse> listTools() {
        return toolRegistry.all().stream()
                .map(t -> new AgentDtos.ToolDescriptorResponse(
                        t.name(), t.description(), t.permissionLevel().name(),
                        t.requiresApprovalByDefault(), t.inputSchema()
                ))
                .toList();
    }

    @PostMapping("/agents/execute")
    public ResponseEntity<AgentDtos.ExecutionResponse> execute(
            Authentication auth,
            @PathVariable UUID tenantId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody ExecuteAgentRequest request
    ) {
        AgentDtos.ExecutionResponse res = agentGateway.execute(
                currentUser(auth), tenantId, request.agentKey(), request.input(),
                request.branchId(), request.customerId(), request.conversationId(),
                request.bookingId(), idempotencyKey
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(res);
    }

    @GetMapping("/agent-executions")
    public PageResponse<AgentDtos.ExecutionResponse> listExecutions(
            Authentication auth,
            @PathVariable UUID tenantId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return executionService.listExecutions(currentUser(auth), tenantId, page, size);
    }

    @GetMapping("/agent-executions/{executionId}")
    public AgentDtos.ExecutionResponse getExecution(
            Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID executionId
    ) {
        return executionService.getExecution(currentUser(auth), tenantId, executionId);
    }

    @GetMapping("/agent-executions/{executionId}/tool-calls")
    public List<AgentDtos.ToolCallResponse> listToolCalls(
            Authentication auth, @PathVariable UUID tenantId, @PathVariable UUID executionId
    ) {
        return executionService.listToolCalls(currentUser(auth), tenantId, executionId);
    }

    @GetMapping("/agent-usage/summary")
    public AgentDtos.UsageSummaryResponse usageSummary(Authentication auth, @PathVariable UUID tenantId) {
        return executionService.summarizeUsage(currentUser(auth), tenantId);
    }

    @GetMapping("/approvals")
    public List<AgentDtos.ApprovalResponse> listApprovals(
            Authentication auth,
            @PathVariable UUID tenantId,
            @RequestParam(required = false) String status
    ) {
        return approvalService.listApprovals(currentUser(auth), tenantId, status);
    }

    @PostMapping("/approvals/{approvalId}/decision")
    public AgentDtos.ApprovalResponse decideApproval(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID approvalId,
            @Valid @RequestBody ApprovalDecisionRequest request
    ) {
        return approvalService.decide(
                currentUser(auth), tenantId, approvalId, request.decision(),
                request.note(), request.parameters()
        );
    }

    @GetMapping("/agent-memory")
    public List<AgentDtos.MemoryEntryResponse> listMemory(
            Authentication auth,
            @PathVariable UUID tenantId,
            @RequestParam(defaultValue = AgentRegistry.BOOKING_AGENT_KEY) String agentKey,
            @RequestParam String scopeKey
    ) {
        return memoryService.list(currentUser(auth), tenantId, agentKey, scopeKey);
    }

    @PostMapping("/agent-evaluations/run")
    public List<AgentDtos.EvaluationResultResponse> runEvaluations(Authentication auth, @PathVariable UUID tenantId) {
        return evaluationService.runSuite(currentUser(auth), tenantId);
    }

    @GetMapping("/agent-evaluations")
    public List<AgentDtos.EvaluationResultResponse> listEvaluations(Authentication auth, @PathVariable UUID tenantId) {
        return evaluationService.listResults(currentUser(auth), tenantId);
    }

    private AuthenticatedUser currentUser(Authentication auth) {
        return (AuthenticatedUser) auth.getPrincipal();
    }

    public record UpdateAgentRequest(
            Boolean enabled,
            String autonomyLevel,
            String modelProvider,
            List<String> allowedTools,
            Integer maxToolCalls,
            Integer maxTokensPerRun,
            Boolean requireApprovalWrites
    ) {}

    public record ExecuteAgentRequest(
            String agentKey,
            @NotBlank @Size(max = 2000) String input,
            UUID branchId,
            UUID customerId,
            UUID conversationId,
            UUID bookingId
    ) {}

    public record ApprovalDecisionRequest(
            @NotBlank String decision,
            @Size(max = 300) String note,
            Map<String, Object> parameters
    ) {}
}
