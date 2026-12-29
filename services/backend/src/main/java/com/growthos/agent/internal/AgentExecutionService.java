package com.growthos.agent.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.shared.web.PageResponse;
import com.growthos.shared.web.ResourceNotFoundException;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class AgentExecutionService {

    private final AgentExecutionRepository executionRepository;
    private final AgentDefinitionRepository definitionRepository;
    private final AgentToolCallRepository toolCallRepository;
    private final AgentApprovalRepository approvalRepository;
    private final AgentUsageRepository usageRepository;
    private final TenantAuthorizationService tenantAuth;

    AgentExecutionService(
            AgentExecutionRepository executionRepository,
            AgentDefinitionRepository definitionRepository,
            AgentToolCallRepository toolCallRepository,
            AgentApprovalRepository approvalRepository,
            AgentUsageRepository usageRepository,
            TenantAuthorizationService tenantAuth
    ) {
        this.executionRepository = executionRepository;
        this.definitionRepository = definitionRepository;
        this.toolCallRepository = toolCallRepository;
        this.approvalRepository = approvalRepository;
        this.usageRepository = usageRepository;
        this.tenantAuth = tenantAuth;
    }

    @Transactional(readOnly = true)
    public PageResponse<AgentDtos.ExecutionResponse> listExecutions(AuthenticatedUser actor, UUID tenantId, int page, int size) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        Map<UUID, String> agentKeys = definitionRepository.findByTenantIdOrderByAgentKeyAsc(tenantId).stream()
                .collect(Collectors.toMap(AgentDefinitionEntity::getId, AgentDefinitionEntity::getAgentKey));
        Page<AgentExecutionEntity> res = executionRepository.findByTenantIdOrderByCreatedAtDesc(
                tenantId, PageRequest.of(PageResponse.clampPage(page), PageResponse.clampSize(size))
        );
        return new PageResponse<>(
                res.getContent().stream().map(e -> toResponse(e, agentKeys.getOrDefault(e.getAgentDefinitionId(), "agent"), null)).toList(),
                res.getNumber(), res.getSize(), res.getTotalElements(), res.getTotalPages()
        );
    }

    @Transactional(readOnly = true)
    public AgentDtos.ExecutionResponse getExecution(AuthenticatedUser actor, UUID tenantId, UUID executionId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        AgentExecutionEntity exec = executionRepository.findByTenantIdAndId(tenantId, executionId)
                .orElseThrow(() -> new ResourceNotFoundException("Agent execution not found."));
        String key = definitionRepository.findByTenantIdAndId(tenantId, exec.getAgentDefinitionId())
                .map(AgentDefinitionEntity::getAgentKey).orElse("agent");
        UUID pendingApprovalId = approvalRepository.findByTenantIdAndStatusOrderByExpiresAtAsc(tenantId, ApprovalStatus.PENDING).stream()
                .filter(a -> a.getExecutionId().equals(executionId))
                .map(AgentApprovalEntity::getId)
                .findFirst().orElse(null);
        return toResponse(exec, key, pendingApprovalId);
    }

    @Transactional(readOnly = true)
    public List<AgentDtos.ToolCallResponse> listToolCalls(AuthenticatedUser actor, UUID tenantId, UUID executionId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        executionRepository.findByTenantIdAndId(tenantId, executionId)
                .orElseThrow(() -> new ResourceNotFoundException("Agent execution not found."));
        return toolCallRepository.findByTenantIdAndExecutionIdOrderByCreatedAtAsc(tenantId, executionId).stream()
                .map(t -> new AgentDtos.ToolCallResponse(
                        t.getId(), t.getExecutionId(), t.getToolName(), t.getPermissionLevel().name(),
                        t.getArgumentsJson(), t.getArgumentsSha256().trim(),
                        t.getPolicyDecision(), t.getPolicyReason(), t.getExecutionStatus(),
                        t.getResultSummaryJson(), t.getErrorMessage(), t.getLatencyMs(), t.getCreatedAt()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public AgentDtos.UsageSummaryResponse summarizeUsage(AuthenticatedUser actor, UUID tenantId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        Object[] row = usageRepository.summarizeTenantUsage(tenantId).get(0);
        return new AgentDtos.UsageSummaryResponse(
                executionRepository.countByTenantId(tenantId),
                executionRepository.countByTenantIdAndStatus(tenantId, AgentExecutionStatus.WAITING_FOR_APPROVAL),
                executionRepository.countByTenantIdAndStatus(tenantId, AgentExecutionStatus.COMPLETED),
                executionRepository.countByTenantIdAndStatus(tenantId, AgentExecutionStatus.FAILED),
                approvalRepository.countByTenantIdAndStatus(tenantId, ApprovalStatus.PENDING),
                ((Number) row[0]).longValue(),
                ((Number) row[1]).longValue(),
                ((Number) row[2]).longValue(),
                "INR",
                true
        );
    }

    void recordUsage(UUID tenantId, UUID executionId, String provider, String model, int inputTokens, int outputTokens, long estimatedCostMicros) {
        usageRepository.save(new AgentUsageEntity(
                UUID.randomUUID(), tenantId, executionId, provider, model,
                inputTokens, outputTokens, estimatedCostMicros, "INR", Instant.now()
        ));
    }

    AgentDtos.ExecutionResponse toResponse(AgentExecutionEntity e, String agentKey, UUID pendingApprovalId) {
        return new AgentDtos.ExecutionResponse(
                e.getId(), e.getAgentDefinitionId(), agentKey, e.getActorUserId(),
                e.getConversationId(), e.getCorrelationId(), e.getStatus().name(),
                e.getUserInputRedacted(), e.getResultSummary(), e.getErrorCode(), e.getErrorMessage(),
                e.getModelProviderUsed(), e.getModelCallsCount(), e.getToolCallsCount(),
                e.getTotalTokens(), e.getDurationMs(), e.getStartedAt(), e.getCompletedAt(),
                pendingApprovalId
        );
    }
}
