package com.growthos.agent.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.shared.tenant.TenantContextHolder;
import com.growthos.shared.web.CorrelationIdFilter;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class AgentGateway {

    private final AgentRegistry agentRegistry;
    private final AgentExecutionRepository executionRepository;
    private final AgentExecutionService executionService;
    private final AgentOrchestrator orchestrator;
    private final TenantAuthorizationService tenantAuth;
    private final AgentAuditService auditService;

    AgentGateway(
            AgentRegistry agentRegistry,
            AgentExecutionRepository executionRepository,
            AgentExecutionService executionService,
            AgentOrchestrator orchestrator,
            TenantAuthorizationService tenantAuth,
            AgentAuditService auditService
    ) {
        this.agentRegistry = agentRegistry;
        this.executionRepository = executionRepository;
        this.executionService = executionService;
        this.orchestrator = orchestrator;
        this.tenantAuth = tenantAuth;
        this.auditService = auditService;
    }

    @Transactional
    public AgentDtos.ExecutionResponse execute(
            AuthenticatedUser actor,
            UUID tenantId,
            String agentKey,
            String userInput,
            UUID branchId,
            UUID customerId,
            UUID conversationId,
            UUID bookingIdForAction,
            String idempotencyKeyRaw
    ) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        TenantContextHolder.setTenantId(tenantId);
        try {
            String idemKey = (idempotencyKeyRaw == null || idempotencyKeyRaw.isBlank()) ? null : idempotencyKeyRaw.trim();
            if (idemKey != null) {
                var existing = executionRepository.findByTenantIdAndIdempotencyKey(tenantId, idemKey);
                if (existing.isPresent()) {
                    return executionService.getExecution(actor, tenantId, existing.get().getId());
                }
            }

            AgentDefinitionEntity agent = agentRegistry.requireAgentForExecution(tenantId, agentKey);
            String redactedInput = AgentJsonUtil.redactText(userInput);
            String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);

            AgentExecutionEntity execution = executionRepository.save(new AgentExecutionEntity(
                    UUID.randomUUID(), tenantId, agent.getId(), actor.userId(), conversationId,
                    idemKey, correlationId, redactedInput, agent.getModelProvider(), Instant.now()
            ));

            auditService.record(tenantId, "USER", actor.userId().toString(), "AGENT_EXECUTION_STARTED",
                    "AGENT_EXECUTION", execution.getId().toString(),
                    Map.of("agentKey", agent.getAgentKey(), "provider", agent.getModelProvider()));

            return orchestrator.runBookingAgent(actor, agent, execution, userInput, branchId, customerId, bookingIdForAction);
        } finally {
            TenantContextHolder.clear();
        }
    }
}
