package com.growthos.agent.internal;

import com.growthos.booking.api.BookingAgentPort;
import com.growthos.identity.api.AuthenticatedUser;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Controlled tool executor enforcing policy decisions, canonical argument hashing,
 * redaction, and execution logging before invoking authorized business ports.
 */
@Service
public class ToolExecutor {

    public record ToolInvocationResult(
            AgentToolCallEntity toolCall,
            AgentPolicyEngine.DecisionType decision,
            boolean succeeded,
            Map<String, Object> data,
            String error
    ) {}

    private final ToolRegistry toolRegistry;
    private final AgentPolicyEngine policyEngine;
    private final AgentToolCallRepository toolCallRepository;
    private final AgentExecutionRepository executionRepository;
    private final BookingAgentPort bookingPort;
    private final AgentAuditService auditService;

    ToolExecutor(
            ToolRegistry toolRegistry,
            AgentPolicyEngine policyEngine,
            AgentToolCallRepository toolCallRepository,
            AgentExecutionRepository executionRepository,
            BookingAgentPort bookingPort,
            AgentAuditService auditService
    ) {
        this.toolRegistry = toolRegistry;
        this.policyEngine = policyEngine;
        this.toolCallRepository = toolCallRepository;
        this.executionRepository = executionRepository;
        this.bookingPort = bookingPort;
        this.auditService = auditService;
    }

    public ToolInvocationResult execute(
            AuthenticatedUser actor,
            AgentDefinitionEntity agent,
            AgentExecutionEntity execution,
            String toolName,
            Map<String, Object> rawArgs,
            boolean hasValidApproval
    ) {
        Instant start = Instant.now();
        Map<String, Object> safeArgs = AgentJsonUtil.redactMap(rawArgs == null ? Map.of() : rawArgs);
        String argsHash = AgentJsonUtil.canonicalHash(rawArgs == null ? Map.of() : rawArgs);
        ToolPermissionLevel perm = toolRegistry.find(toolName)
                .map(ToolRegistry.ToolDescriptor::permissionLevel)
                .orElse(ToolPermissionLevel.SENSITIVE_WRITE);

        AgentPolicyEngine.PolicyDecision decision = policyEngine.evaluate(
                agent, execution, toolName, rawArgs == null ? Map.of() : rawArgs, hasValidApproval, start
        );

        if (decision.type() == AgentPolicyEngine.DecisionType.DENY) {
            AgentToolCallEntity denied = toolCallRepository.save(new AgentToolCallEntity(
                    UUID.randomUUID(), execution.getTenantId(), execution.getId(), toolName,
                    perm, safeArgs, argsHash, "DENY", decision.reason(),
                    "DENIED", null, decision.reason(), 0L, start
            ));
            auditService.recordSecurity(execution.getTenantId(), "AI_AGENT", agent.getAgentKey(),
                    "AGENT_TOOL_DENIED", "AGENT_EXECUTION", execution.getId().toString(),
                    Map.of("tool", toolName, "reason", decision.reason()));
            return new ToolInvocationResult(denied, decision.type(), false, Map.of(), decision.reason());
        }

        if (decision.type() == AgentPolicyEngine.DecisionType.REQUIRE_APPROVAL) {
            AgentToolCallEntity pending = toolCallRepository.save(new AgentToolCallEntity(
                    UUID.randomUUID(), execution.getTenantId(), execution.getId(), toolName,
                    perm, safeArgs, argsHash, "REQUIRE_APPROVAL", decision.reason(),
                    "PENDING_APPROVAL", null, null, 0L, start
            ));
            return new ToolInvocationResult(pending, decision.type(), false, Map.of(), null);
        }

        long t0 = System.currentTimeMillis();
        execution.incrementToolCall(start);
        executionRepository.save(execution);

        try {
            Map<String, Object> result = invokeTool(actor, execution.getTenantId(), execution.getId(), toolName, rawArgs == null ? Map.of() : rawArgs);
            long latency = System.currentTimeMillis() - t0;
            AgentToolCallEntity ok = toolCallRepository.save(new AgentToolCallEntity(
                    UUID.randomUUID(), execution.getTenantId(), execution.getId(), toolName,
                    perm, safeArgs, argsHash, "ALLOW", decision.reason(),
                    "SUCCEEDED", AgentJsonUtil.redactMap(result), null, latency, start
            ));
            return new ToolInvocationResult(ok, decision.type(), true, result, null);
        } catch (Exception ex) {
            long latency = System.currentTimeMillis() - t0;
            String errMsg = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            AgentToolCallEntity failed = toolCallRepository.save(new AgentToolCallEntity(
                    UUID.randomUUID(), execution.getTenantId(), execution.getId(), toolName,
                    perm, safeArgs, argsHash, "ALLOW", decision.reason(),
                    "FAILED", null, errMsg.substring(0, Math.min(390, errMsg.length())), latency, start
            ));
            return new ToolInvocationResult(failed, decision.type(), false, Map.of(), errMsg);
        }
    }

    /**
     * Executes an already-persisted tool call after human approval passes validation.
     */
    Map<String, Object> executeApprovedTool(
            AuthenticatedUser actor,
            UUID tenantId,
            UUID executionId,
            AgentToolCallEntity toolCall,
            Map<String, Object> validatedArgs
    ) {
        long t0 = System.currentTimeMillis();
        try {
            Map<String, Object> result = invokeTool(actor, tenantId, executionId, toolCall.getToolName(), validatedArgs);
            toolCall.markOutcome("SUCCEEDED", AgentJsonUtil.redactMap(result), null, System.currentTimeMillis() - t0);
            toolCallRepository.save(toolCall);
            return result;
        } catch (Exception ex) {
            String errMsg = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            toolCall.markOutcome("FAILED", null, errMsg.substring(0, Math.min(390, errMsg.length())), System.currentTimeMillis() - t0);
            toolCallRepository.save(toolCall);
            throw ex;
        }
    }

    private Map<String, Object> invokeTool(
            AuthenticatedUser actor, UUID tenantId, UUID executionId, String toolName, Map<String, Object> args
    ) {
        return switch (toolName) {
            case "searchServices" -> {
                String query = args.get("query") == null ? null : String.valueOf(args.get("query"));
                List<BookingAgentPort.ServiceSummary> list = bookingPort.searchServices(actor, tenantId, query);
                List<Map<String, Object>> items = list.stream().map(s -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", s.id().toString());
                    m.put("name", s.name());
                    m.put("durationMinutes", s.durationMinutes());
                    m.put("priceMinorUnits", s.priceMinorUnits());
                    m.put("currency", s.currency());
                    m.put("branchIds", s.branchIds().stream().map(UUID::toString).toList());
                    return m;
                }).toList();
                yield Map.of("count", items.size(), "services", items);
            }
            case "getAvailableSlots" -> {
                UUID branchId = requireUuid(args, "branchId");
                UUID serviceId = requireUuid(args, "serviceId");
                LocalDate date = LocalDate.parse(requireString(args, "date"));
                UUID resourceId = args.get("resourceId") == null ? null : UUID.fromString(String.valueOf(args.get("resourceId")));
                List<BookingAgentPort.SlotSummary> slots = bookingPort.getAvailableSlots(actor, tenantId, branchId, serviceId, date, resourceId);
                List<Map<String, Object>> items = slots.stream().map(s -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("resourceId", s.resourceId().toString());
                    m.put("resourceName", s.resourceName());
                    m.put("branchId", s.branchId().toString());
                    m.put("branchTimezone", s.branchTimezone());
                    m.put("startAt", s.startAt().toString());
                    m.put("endAt", s.endAt().toString());
                    m.put("localStartTime", s.localStartTime());
                    m.put("localEndTime", s.localEndTime());
                    m.put("priceMinorUnits", s.priceMinorUnits());
                    m.put("currency", s.currency());
                    return m;
                }).toList();
                yield Map.of("count", items.size(), "slots", items);
            }
            case "getBookingDetails" -> toBookingMap(bookingPort.getBookingDetails(actor, tenantId, requireUuid(args, "bookingId")));
            case "prepareBooking" -> {
                Map<String, Object> prepared = new LinkedHashMap<>();
                prepared.put("branchId", requireUuid(args, "branchId").toString());
                prepared.put("customerId", requireUuid(args, "customerId").toString());
                prepared.put("serviceId", requireUuid(args, "serviceId").toString());
                prepared.put("resourceId", requireUuid(args, "resourceId").toString());
                prepared.put("startAt", Instant.parse(requireString(args, "startAt")).toString());
                if (args.get("notes") != null) prepared.put("notes", String.valueOf(args.get("notes")));
                yield prepared;
            }
            case "createBooking" -> toBookingMap(bookingPort.createBooking(
                    actor, tenantId,
                    requireUuid(args, "branchId"),
                    requireUuid(args, "customerId"),
                    requireUuid(args, "serviceId"),
                    requireUuid(args, "resourceId"),
                    Instant.parse(requireString(args, "startAt")),
                    args.get("notes") == null ? "Booked via GrowthOS BookingAgent" : String.valueOf(args.get("notes")),
                    "agent:" + executionId
            ));
            case "rescheduleBooking" -> toBookingMap(bookingPort.rescheduleBooking(
                    actor, tenantId,
                    requireUuid(args, "bookingId"),
                    args.get("resourceId") == null ? null : UUID.fromString(String.valueOf(args.get("resourceId"))),
                    Instant.parse(requireString(args, "newStartAt")),
                    args.get("reason") == null ? "Approved agent reschedule" : String.valueOf(args.get("reason"))
            ));
            case "cancelBooking" -> toBookingMap(bookingPort.cancelBooking(
                    actor, tenantId,
                    requireUuid(args, "bookingId"),
                    args.get("reason") == null ? "Approved agent cancellation" : String.valueOf(args.get("reason"))
            ));
            default -> throw new IllegalArgumentException("Unsupported tool: " + toolName);
        };
    }

    private Map<String, Object> toBookingMap(BookingAgentPort.BookingSummary b) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("bookingId", b.id().toString());
        m.put("bookingRef", b.bookingRef());
        m.put("status", b.status());
        m.put("serviceName", b.serviceName());
        m.put("resourceName", b.resourceName());
        m.put("customerName", b.customerName());
        m.put("startAt", b.startAt().toString());
        m.put("endAt", b.endAt().toString());
        m.put("branchTimezone", b.branchTimezone());
        m.put("priceMinorUnits", b.priceMinorUnits());
        m.put("currency", b.currency());
        return m;
    }

    private UUID requireUuid(Map<String, Object> args, String key) {
        return UUID.fromString(requireString(args, key));
    }

    private String requireString(Map<String, Object> args, String key) {
        Object val = args.get(key);
        if (val == null || String.valueOf(val).isBlank()) {
            throw new IllegalArgumentException("Missing required tool argument: " + key);
        }
        return String.valueOf(val).trim();
    }
}
