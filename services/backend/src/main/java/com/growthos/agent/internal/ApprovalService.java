package com.growthos.agent.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.shared.web.ConflictException;
import com.growthos.shared.web.ResourceNotFoundException;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ApprovalService {

    private static final Duration DEFAULT_EXPIRY = Duration.ofMinutes(30);

    private final AgentApprovalRepository approvalRepository;
    private final AgentExecutionRepository executionRepository;
    private final AgentToolCallRepository toolCallRepository;
    private final ToolExecutor toolExecutor;
    private final TenantAuthorizationService tenantAuth;
    private final AgentAuditService auditService;

    ApprovalService(
            AgentApprovalRepository approvalRepository,
            AgentExecutionRepository executionRepository,
            AgentToolCallRepository toolCallRepository,
            ToolExecutor toolExecutor,
            TenantAuthorizationService tenantAuth,
            AgentAuditService auditService
    ) {
        this.approvalRepository = approvalRepository;
        this.executionRepository = executionRepository;
        this.toolCallRepository = toolCallRepository;
        this.toolExecutor = toolExecutor;
        this.tenantAuth = tenantAuth;
        this.auditService = auditService;
    }

    @Transactional
    AgentApprovalEntity requestApproval(
            UUID tenantId,
            UUID executionId,
            AgentToolCallEntity toolCall,
            String agentKey,
            Map<String, Object> exactParameters,
            UUID requestedByUserId,
            Duration ttl
    ) {
        Instant now = Instant.now();
        Map<String, Object> safeParams = AgentJsonUtil.canonicalizeMap(exactParameters);
        String hash = AgentJsonUtil.canonicalHash(safeParams);
        Instant expiresAt = now.plus(ttl == null ? DEFAULT_EXPIRY : ttl);

        AgentApprovalEntity entity = new AgentApprovalEntity(
                UUID.randomUUID(), tenantId, executionId, toolCall.getId(), agentKey,
                toolCall.getToolName(), toolCall.getPermissionLevel(),
                safeParams, hash, "MANAGER", requestedByUserId, expiresAt, now
        );
        approvalRepository.save(entity);

        auditService.record(tenantId, "AI_AGENT", agentKey, "AGENT_APPROVAL_REQUESTED",
                "AGENT_APPROVAL", entity.getId().toString(),
                Map.of("tool", toolCall.getToolName(), "expiresAt", expiresAt.toString()));

        return entity;
    }

    @Transactional(readOnly = true)
    public List<AgentDtos.ApprovalResponse> listApprovals(AuthenticatedUser actor, UUID tenantId, String statusFilter) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        List<AgentApprovalEntity> items = (statusFilter == null || statusFilter.isBlank())
                ? approvalRepository.findByTenantIdOrderByCreatedAtDesc(tenantId)
                : approvalRepository.findByTenantIdAndStatusOrderByExpiresAtAsc(tenantId, ApprovalStatus.valueOf(statusFilter.trim().toUpperCase()));
        return items.stream().map(this::toResponse).toList();
    }

    @Transactional
    public AgentDtos.ApprovalResponse decide(
            AuthenticatedUser actor,
            UUID tenantId,
            UUID approvalId,
            String decisionRaw,
            String note,
            Map<String, Object> suppliedParameters
    ) {
        tenantAuth.requireManager(actor.userId(), tenantId);

        AgentApprovalEntity approval = approvalRepository.findByTenantIdAndIdForUpdate(tenantId, approvalId)
                .orElseThrow(() -> new ResourceNotFoundException("Approval request not found."));

        Instant now = Instant.now();
        if (approval.getStatus() != ApprovalStatus.PENDING || approval.isExecutedOnce()) {
            auditService.recordSecurity(tenantId, "USER", actor.userId().toString(),
                    "AGENT_APPROVAL_REPLAY_BLOCKED", "AGENT_APPROVAL", approvalId.toString(),
                    Map.of("status", approval.getStatus().name()));
            throw new ConflictException("Approval request has already been decided or executed.");
        }

        if (approval.getExpiresAt().isBefore(now)) {
            approval.markExpired();
            approvalRepository.save(approval);
            AgentExecutionEntity exec = executionRepository.findByTenantIdAndId(tenantId, approval.getExecutionId()).orElse(null);
            if (exec != null) {
                exec.markFailed("APPROVAL_EXPIRED", "Approval window expired before decision.", Duration.between(exec.getStartedAt(), now).toMillis(), now);
                executionRepository.save(exec);
            }
            auditService.recordSecurity(tenantId, "SYSTEM", "approval-service",
                    "AGENT_APPROVAL_EXPIRED", "AGENT_APPROVAL", approvalId.toString(),
                    Map.of("tool", approval.getToolName()));
            throw new ConflictException("Approval request has expired.");
        }

        String decision = decisionRaw == null ? "" : decisionRaw.trim().toUpperCase();
        AgentExecutionEntity exec = executionRepository.findByTenantIdAndId(tenantId, approval.getExecutionId())
                .orElseThrow(() -> new ResourceNotFoundException("Linked agent execution not found."));

        if ("REJECT".equals(decision)) {
            approval.reject(actor.userId(), note, now);
            approvalRepository.save(approval);
            exec.markCancelled("Rejected by authorized reviewer" + (note == null || note.isBlank() ? "." : ": " + note.trim()), now);
            executionRepository.save(exec);
            auditService.record(tenantId, "USER", actor.userId().toString(),
                    "AGENT_APPROVAL_REJECTED", "AGENT_APPROVAL", approvalId.toString(),
                    Map.of("tool", approval.getToolName()));
            return toResponse(approval);
        }

        if (!"APPROVE".equals(decision)) {
            throw new IllegalArgumentException("Decision must be APPROVE or REJECT.");
        }

        // Verify immutable canonical argument hash (detects tampering if client/agent mutates parameters).
        Map<String, Object> targetArgs = suppliedParameters != null ? suppliedParameters : approval.getParametersJson();
        String computedHash = AgentJsonUtil.canonicalHash(targetArgs);
        boolean hashMatches = MessageDigest.isEqual(
                approval.getParametersSha256().trim().getBytes(StandardCharsets.UTF_8),
                computedHash.getBytes(StandardCharsets.UTF_8)
        );
        if (!hashMatches) {
            auditService.recordSecurity(tenantId, "USER", actor.userId().toString(),
                    "AGENT_APPROVAL_TAMPER_BLOCKED", "AGENT_APPROVAL", approvalId.toString(),
                    Map.of("tool", approval.getToolName()));
            throw new ConflictException("Approval parameters do not match the immutable approved request.");
        }

        approval.approve(actor.userId(), note, now);
        approval.markExecuted(now);
        approvalRepository.saveAndFlush(approval);

        AgentToolCallEntity toolCall = approval.getToolCallId() == null ? null
                : toolCallRepository.findByTenantIdAndId(tenantId, approval.getToolCallId()).orElse(null);

        try {
            Map<String, Object> result = toolCall != null
                    ? toolExecutor.executeApprovedTool(actor, tenantId, exec.getId(), toolCall, approval.getParametersJson())
                    : Map.of();

            String summary = toolCall != null && result.containsKey("bookingRef")
                    ? "Approved and executed " + approval.getToolName() + " (ref: " + result.get("bookingRef") + ", status: " + result.get("status") + ")."
                    : "Approved and executed " + approval.getToolName() + ".";
            exec.markCompleted(summary, Duration.between(exec.getStartedAt(), Instant.now()).toMillis(), Instant.now());
            executionRepository.save(exec);

            auditService.record(tenantId, "USER", actor.userId().toString(),
                    "AGENT_APPROVAL_APPROVED", "AGENT_APPROVAL", approvalId.toString(),
                    Map.of("tool", approval.getToolName(), "executionId", exec.getId().toString()));
        } catch (Exception ex) {
            String err = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            exec.markFailed("TOOL_EXECUTION_FAILED", err, Duration.between(exec.getStartedAt(), Instant.now()).toMillis(), Instant.now());
            executionRepository.save(exec);
            auditService.record(tenantId, "SYSTEM", "approval-service",
                    "AGENT_APPROVED_TOOL_FAILED", "AGENT_EXECUTION", exec.getId().toString(),
                    Map.of("tool", approval.getToolName(), "error", err));
            throw ex;
        }

        return toResponse(approval);
    }

    private AgentDtos.ApprovalResponse toResponse(AgentApprovalEntity a) {
        return new AgentDtos.ApprovalResponse(
                a.getId(), a.getExecutionId(), a.getToolCallId(), a.getAgentKey(),
                a.getToolName(), a.getPermissionLevel().name(), a.getParametersJson(),
                a.getParametersSha256().trim(), a.getRequiredRole(), a.getStatus().name(),
                a.getRequestedByUserId(), a.getDecidedByUserId(), a.getDecisionNote(),
                a.isExecutedOnce(), a.getExpiresAt(), a.getDecidedAt(), a.getExecutedAt(), a.getCreatedAt()
        );
    }
}
