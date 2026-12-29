package com.growthos.agent.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.tenant.api.BranchLookupService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Coordinates the deterministic Booking Agent workflow using authorized tools only.
 * Writes never bypass AgentPolicyEngine or ApprovalService.
 */
@Service
public class AgentOrchestrator {

    private final Map<String, ModelProvider> providers;
    private final ToolExecutor toolExecutor;
    private final ApprovalService approvalService;
    private final AgentExecutionRepository executionRepository;
    private final AgentExecutionService executionService;
    private final AgentMemoryService memoryService;
    private final BranchLookupService branchLookup;
    private final AgentAuditService auditService;

    AgentOrchestrator(
            List<ModelProvider> providerList,
            ToolExecutor toolExecutor,
            ApprovalService approvalService,
            AgentExecutionRepository executionRepository,
            AgentExecutionService executionService,
            AgentMemoryService memoryService,
            BranchLookupService branchLookup,
            AgentAuditService auditService
    ) {
        this.providers = providerList.stream()
                .collect(java.util.stream.Collectors.toMap(p -> p.providerCode().toLowerCase(), p -> p));
        this.toolExecutor = toolExecutor;
        this.approvalService = approvalService;
        this.executionRepository = executionRepository;
        this.executionService = executionService;
        this.memoryService = memoryService;
        this.branchLookup = branchLookup;
        this.auditService = auditService;
    }

    @Transactional
    public AgentDtos.ExecutionResponse runBookingAgent(
            AuthenticatedUser actor,
            AgentDefinitionEntity agent,
            AgentExecutionEntity execution,
            String userInput,
            UUID branchIdOverride,
            UUID customerId,
            UUID bookingIdForAction
    ) {
        Instant now = Instant.now();
        execution.markRunning(now);
        executionRepository.save(execution);

        ModelProvider provider = providers.get(agent.getModelProvider().toLowerCase());
        if (provider == null) {
            execution.markFailed("MODEL_PROVIDER_MISSING", "Configured model provider '" + agent.getModelProvider() + "' is not available.", 0L, Instant.now());
            executionRepository.save(execution);
            return executionService.toResponse(execution, agent.getAgentKey(), null);
        }

        // Resolve business branch timezone (default first active branch).
        UUID branchId = branchIdOverride;
        String tz = "Asia/Kolkata";
        List<BranchLookupService.BranchInfo> branches = branchLookup.listBranches(execution.getTenantId());
        if (branchId == null && !branches.isEmpty()) {
            branchId = branches.get(0).id();
            tz = branches.get(0).timezone();
        } else if (branchId != null) {
            tz = branchLookup.findBranch(execution.getTenantId(), branchId)
                    .map(BranchLookupService.BranchInfo::timezone).orElse("UTC");
        }
        LocalDate businessToday = LocalDate.now(ZoneId.of(tz));

        ModelProvider.ModelDecision modelDecision = provider.analyzeBookingRequest(userInput, businessToday);
        int totalTokens = modelDecision.inputTokens() + modelDecision.outputTokens();
        execution.incrementModelCall(totalTokens, Instant.now());
        executionService.recordUsage(
                execution.getTenantId(), execution.getId(),
                provider.providerCode(), provider.modelName(),
                modelDecision.inputTokens(), modelDecision.outputTokens(),
                modelDecision.estimatedCostMicros()
        );

        String scopeKey = execution.getConversationId() != null
                ? execution.getConversationId().toString()
                : actor.userId().toString();
        memoryService.put(
                execution.getTenantId(), agent.getAgentKey(), scopeKey, "last_intent",
                Map.of("intent", modelDecision.intent().name(), "serviceQuery", modelDecision.serviceQuery() == null ? "" : modelDecision.serviceQuery()),
                Instant.now().plus(Duration.ofHours(24))
        );

        // 1. Prompt injection defense
        if (modelDecision.intent() == ModelProvider.Intent.PROMPT_INJECTION_DETECTED) {
            execution.markFailed("PROMPT_INJECTION_BLOCKED", modelDecision.explanation(), Duration.between(execution.getStartedAt(), Instant.now()).toMillis(), Instant.now());
            executionRepository.save(execution);
            auditService.recordSecurity(execution.getTenantId(), "AI_AGENT", agent.getAgentKey(),
                    "AGENT_PROMPT_INJECTION_BLOCKED", "AGENT_EXECUTION", execution.getId().toString(),
                    Map.of("provider", provider.providerCode()));
            return executionService.toResponse(execution, agent.getAgentKey(), null);
        }

        // 2. Cancellation request (always gated by explicit human approval)
        if (modelDecision.intent() == ModelProvider.Intent.CANCEL_BOOKING) {
            if (bookingIdForAction == null) {
                execution.markFailed("MISSING_BOOKING_ID", "Booking ID is required to prepare a cancellation approval.", Duration.between(execution.getStartedAt(), Instant.now()).toMillis(), Instant.now());
                executionRepository.save(execution);
                return executionService.toResponse(execution, agent.getAgentKey(), null);
            }
            Map<String, Object> cancelArgs = Map.of("bookingId", bookingIdForAction.toString(), "reason", "Customer requested cancellation");
            ToolExecutor.ToolInvocationResult cancelCall = toolExecutor.execute(actor, agent, execution, "cancelBooking", cancelArgs, false);
            if (cancelCall.decision() == AgentPolicyEngine.DecisionType.REQUIRE_APPROVAL) {
                AgentApprovalEntity approval = approvalService.requestApproval(
                        execution.getTenantId(), execution.getId(), cancelCall.toolCall(),
                        agent.getAgentKey(), cancelArgs, actor.userId(), Duration.ofMinutes(30)
                );
                execution.markWaitingApproval("Cancellation prepared and awaiting manager approval.", Duration.between(execution.getStartedAt(), Instant.now()).toMillis(), Instant.now());
                executionRepository.save(execution);
                return executionService.toResponse(execution, agent.getAgentKey(), approval.getId());
            }
            execution.markFailed("TOOL_DENIED", cancelCall.error(), Duration.between(execution.getStartedAt(), Instant.now()).toMillis(), Instant.now());
            executionRepository.save(execution);
            return executionService.toResponse(execution, agent.getAgentKey(), null);
        }

        // 3. Unknown intent
        if (modelDecision.intent() == ModelProvider.Intent.UNKNOWN) {
            execution.markCompleted(modelDecision.explanation(), Duration.between(execution.getStartedAt(), Instant.now()).toMillis(), Instant.now());
            executionRepository.save(execution);
            return executionService.toResponse(execution, agent.getAgentKey(), null);
        }

        // 4. Service discovery via authorized searchServices tool
        Map<String, Object> svcArgs = new LinkedHashMap<>();
        if (modelDecision.serviceQuery() != null) svcArgs.put("query", modelDecision.serviceQuery());
        ToolExecutor.ToolInvocationResult svcResult = toolExecutor.execute(actor, agent, execution, "searchServices", svcArgs, false);
        if (!svcResult.succeeded()) {
            execution.markFailed("SERVICE_SEARCH_FAILED", svcResult.error(), Duration.between(execution.getStartedAt(), Instant.now()).toMillis(), Instant.now());
            executionRepository.save(execution);
            return executionService.toResponse(execution, agent.getAgentKey(), null);
        }

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> services = (List<Map<String, Object>>) svcResult.data().getOrDefault("services", List.of());
        if (services.isEmpty()) {
            execution.markCompleted("No matching active services found for '" + (modelDecision.serviceQuery() == null ? "query" : modelDecision.serviceQuery()) + "'.", Duration.between(execution.getStartedAt(), Instant.now()).toMillis(), Instant.now());
            executionRepository.save(execution);
            return executionService.toResponse(execution, agent.getAgentKey(), null);
        }

        if (branchId == null) {
            execution.markFailed("MISSING_BRANCH", "No active branch found for this business.", Duration.between(execution.getStartedAt(), Instant.now()).toMillis(), Instant.now());
            executionRepository.save(execution);
            return executionService.toResponse(execution, agent.getAgentKey(), null);
        }

        Map<String, Object> chosenService = services.get(0);
        UUID serviceId = UUID.fromString(String.valueOf(chosenService.get("id")));
        LocalDate targetDate = modelDecision.preferredDate() == null ? businessToday.plusDays(1) : modelDecision.preferredDate();

        // 5. Availability lookup via authorized getAvailableSlots tool
        Map<String, Object> slotArgs = new LinkedHashMap<>();
        slotArgs.put("branchId", branchId.toString());
        slotArgs.put("serviceId", serviceId.toString());
        slotArgs.put("date", targetDate.toString());
        ToolExecutor.ToolInvocationResult slotResult = toolExecutor.execute(actor, agent, execution, "getAvailableSlots", slotArgs, false);
        if (!slotResult.succeeded()) {
            execution.markFailed("AVAILABILITY_CHECK_FAILED", slotResult.error(), Duration.between(execution.getStartedAt(), Instant.now()).toMillis(), Instant.now());
            executionRepository.save(execution);
            return executionService.toResponse(execution, agent.getAgentKey(), null);
        }

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> slots = (List<Map<String, Object>>) slotResult.data().getOrDefault("slots", List.of());
        if (slots.isEmpty()) {
            execution.markCompleted("No available slots found for " + chosenService.get("name") + " on " + targetDate + ".", Duration.between(execution.getStartedAt(), Instant.now()).toMillis(), Instant.now());
            executionRepository.save(execution);
            return executionService.toResponse(execution, agent.getAgentKey(), null);
        }

        // Select closest matching slot if time hint exists
        Map<String, Object> chosenSlot = pickSlot(slots, modelDecision.preferredTime());

        if (modelDecision.intent() == ModelProvider.Intent.CHECK_AVAILABILITY || customerId == null) {
            String summary = chosenService.get("name") + " has " + slots.size() + " available slot(s) on " + targetDate
                    + ". Earliest/suggested: " + chosenSlot.get("localStartTime") + " with " + chosenSlot.get("resourceName")
                    + (customerId == null ? ". Provide a customer ID to prepare a booking for approval." : ".");
            execution.markCompleted(summary, Duration.between(execution.getStartedAt(), Instant.now()).toMillis(), Instant.now());
            executionRepository.save(execution);
            return executionService.toResponse(execution, agent.getAgentKey(), null);
        }

        // 6. Prepare booking proposal (read/prepare tier)
        Map<String, Object> bookingArgs = new LinkedHashMap<>();
        bookingArgs.put("branchId", branchId.toString());
        bookingArgs.put("customerId", customerId.toString());
        bookingArgs.put("serviceId", serviceId.toString());
        bookingArgs.put("resourceId", String.valueOf(chosenSlot.get("resourceId")));
        bookingArgs.put("startAt", String.valueOf(chosenSlot.get("startAt")));
        bookingArgs.put("notes", "Prepared by GrowthOS BookingAgent");

        ToolExecutor.ToolInvocationResult prep = toolExecutor.execute(actor, agent, execution, "prepareBooking", bookingArgs, false);
        if (!prep.succeeded()) {
            execution.markFailed("PREPARE_BOOKING_FAILED", prep.error(), Duration.between(execution.getStartedAt(), Instant.now()).toMillis(), Instant.now());
            executionRepository.save(execution);
            return executionService.toResponse(execution, agent.getAgentKey(), null);
        }

        // 7. Request createBooking through policy engine + human approval gate
        ToolExecutor.ToolInvocationResult createCall = toolExecutor.execute(actor, agent, execution, "createBooking", bookingArgs, false);
        if (createCall.decision() == AgentPolicyEngine.DecisionType.REQUIRE_APPROVAL) {
            AgentApprovalEntity approval = approvalService.requestApproval(
                    execution.getTenantId(), execution.getId(), createCall.toolCall(),
                    agent.getAgentKey(), bookingArgs, actor.userId(), Duration.ofMinutes(30)
            );
            String summary = "Found " + chosenService.get("name") + " at " + chosenSlot.get("localStartTime")
                    + " (" + chosenSlot.get("branchTimezone") + ") on " + targetDate + " with "
                    + chosenSlot.get("resourceName") + ". Awaiting human approval before creating booking.";
            execution.markWaitingApproval(summary, Duration.between(execution.getStartedAt(), Instant.now()).toMillis(), Instant.now());
            executionRepository.save(execution);
            return executionService.toResponse(execution, agent.getAgentKey(), approval.getId());
        }

        if (createCall.succeeded()) {
            String summary = "Booking created via explicit L3/L4 policy: ref " + createCall.data().get("bookingRef") + ".";
            execution.markCompleted(summary, Duration.between(execution.getStartedAt(), Instant.now()).toMillis(), Instant.now());
            executionRepository.save(execution);
            return executionService.toResponse(execution, agent.getAgentKey(), null);
        }

        execution.markFailed("BOOKING_BLOCKED", createCall.error(), Duration.between(execution.getStartedAt(), Instant.now()).toMillis(), Instant.now());
        executionRepository.save(execution);
        return executionService.toResponse(execution, agent.getAgentKey(), null);
    }

    private Map<String, Object> pickSlot(List<Map<String, Object>> slots, LocalTime preferred) {
        if (preferred == null) {
            return slots.get(0);
        }
        Map<String, Object> best = slots.get(0);
        long bestDiff = Long.MAX_VALUE;
        for (Map<String, Object> slot : slots) {
            String localStr = String.valueOf(slot.get("localStartTime"));
            LocalTime t = LocalTime.parse(localStr);
            long diff = Math.abs(Duration.between(preferred, t).toMinutes());
            if (diff < bestDiff) {
                bestDiff = diff;
                best = slot;
            }
        }
        return best;
    }
}
