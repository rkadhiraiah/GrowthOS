package com.growthos.agent.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.shared.web.ConflictException;
import com.growthos.shared.web.ResourceNotFoundException;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class AgentRegistry {

    public static final String BOOKING_AGENT_KEY = "booking-agent";
    private static final List<String> DEFAULT_BOOKING_TOOLS = List.of(
            "searchServices", "getAvailableSlots", "getBookingDetails",
            "prepareBooking", "createBooking", "rescheduleBooking", "cancelBooking"
    );

    private final AgentDefinitionRepository definitionRepository;
    private final ToolRegistry toolRegistry;
    private final TenantAuthorizationService tenantAuth;
    private final AgentAuditService auditService;

    AgentRegistry(
            AgentDefinitionRepository definitionRepository,
            ToolRegistry toolRegistry,
            TenantAuthorizationService tenantAuth,
            AgentAuditService auditService
    ) {
        this.definitionRepository = definitionRepository;
        this.toolRegistry = toolRegistry;
        this.tenantAuth = tenantAuth;
        this.auditService = auditService;
    }

    @Transactional
    public List<AgentDtos.AgentDefinitionResponse> listAgents(AuthenticatedUser actor, UUID tenantId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        ensureDefaultBookingAgent(tenantId);
        return definitionRepository.findByTenantIdOrderByAgentKeyAsc(tenantId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public AgentDefinitionEntity requireAgentForExecution(UUID tenantId, String agentKey) {
        String key = (agentKey == null || agentKey.isBlank()) ? BOOKING_AGENT_KEY : agentKey.trim().toLowerCase(Locale.ROOT);
        if (BOOKING_AGENT_KEY.equals(key)) {
            ensureDefaultBookingAgent(tenantId);
        }
        AgentDefinitionEntity def = definitionRepository.findByTenantIdAndAgentKey(tenantId, key)
                .orElseThrow(() -> new ResourceNotFoundException("Agent '" + key + "' not found for this business."));
        if (!def.isEnabled()) {
            throw new ConflictException("Agent '" + key + "' is disabled.");
        }
        return def;
    }

    @Transactional
    public AgentDtos.AgentDefinitionResponse updateAgent(
            AuthenticatedUser actor,
            UUID tenantId,
            UUID agentId,
            Boolean enabled,
            String autonomyLevelRaw,
            String modelProvider,
            List<String> allowedTools,
            Integer maxToolCalls,
            Integer maxTokensPerRun,
            Boolean requireApprovalWrites
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        AgentDefinitionEntity entity = definitionRepository.findByTenantIdAndId(tenantId, agentId)
                .orElseThrow(() -> new ResourceNotFoundException("Agent definition not found."));

        AutonomyLevel autonomy = null;
        if (autonomyLevelRaw != null && !autonomyLevelRaw.isBlank()) {
            try {
                autonomy = AutonomyLevel.valueOf(autonomyLevelRaw.trim().toUpperCase(Locale.ROOT));
            } catch (Exception ex) {
                throw new IllegalArgumentException("Invalid autonomy level: " + autonomyLevelRaw);
            }
        }
        if (allowedTools != null) {
            for (String tool : allowedTools) {
                if (toolRegistry.find(tool).isEmpty()) {
                    throw new IllegalArgumentException("Unknown tool in allowlist: " + tool);
                }
            }
        }

        entity.updateConfig(enabled, autonomy, modelProvider, allowedTools, maxToolCalls, maxTokensPerRun, requireApprovalWrites, Instant.now());
        definitionRepository.save(entity);

        auditService.record(tenantId, "USER", actor.userId().toString(), "AGENT_UPDATED",
                "AGENT_DEFINITION", entity.getId().toString(),
                Map.of("agentKey", entity.getAgentKey(), "enabled", entity.isEnabled(), "autonomy", entity.getAutonomyLevel().name()));

        return toResponse(entity);
    }

    AgentDefinitionEntity ensureDefaultBookingAgent(UUID tenantId) {
        return definitionRepository.findByTenantIdAndAgentKey(tenantId, BOOKING_AGENT_KEY)
                .orElseGet(() -> {
                    AgentDefinitionEntity def = new AgentDefinitionEntity(
                            UUID.randomUUID(), tenantId, BOOKING_AGENT_KEY,
                            "Booking Agent",
                            "Discovers services, checks slot availability, prepares bookings, and executes authorized actions.",
                            AutonomyLevel.L2, MockModelProvider.CODE, "mock-deterministic-v1",
                            DEFAULT_BOOKING_TOOLS, 8, 4, 4000, 30, true, true, Instant.now()
                    );
                    return definitionRepository.save(def);
                });
    }

    private AgentDtos.AgentDefinitionResponse toResponse(AgentDefinitionEntity d) {
        return new AgentDtos.AgentDefinitionResponse(
                d.getId(), d.getAgentKey(), d.getDisplayName(), d.getDescription(),
                d.getAutonomyLevel().name(), d.getModelProvider(), d.getModelName(),
                d.getAllowedTools(), d.getMaxToolCalls(), d.getMaxModelCalls(),
                d.getMaxTokensPerRun(), d.getMaxDurationSeconds(), d.isRequireApprovalWrites(),
                d.isEnabled(), MockModelProvider.CODE.equalsIgnoreCase(d.getModelProvider()), d.getUpdatedAt()
        );
    }
}
