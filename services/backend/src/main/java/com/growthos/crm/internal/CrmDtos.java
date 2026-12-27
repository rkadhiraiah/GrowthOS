package com.growthos.crm.internal;

import com.growthos.shared.web.PageResponse;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class CrmDtos {

    private CrmDtos() {
    }

    public record CustomerResponse(
            UUID id,
            UUID tenantId,
            String firstName,
            String lastName,
            String email,
            String phone,
            String companyName,
            String source,
            String status,
            Instant createdAt,
            Instant updatedAt,
            Instant archivedAt
    ) {
    }

    public record CustomerNoteResponse(
            UUID id,
            UUID customerId,
            UUID authorUserId,
            String authorName,
            String body,
            Instant createdAt,
            Instant updatedAt,
            Instant archivedAt
    ) {
    }

    public record LeadResponse(
            UUID id,
            UUID tenantId,
            UUID customerId,
            String customerName,
            String title,
            String description,
            String status,
            String source,
            BigDecimal estimatedValue,
            String currency,
            UUID assignedTo,
            String assigneeName,
            Instant createdAt,
            Instant updatedAt,
            Instant closedAt
    ) {
    }

    public record LeadActivityResponse(
            UUID id,
            UUID leadId,
            String activityType,
            UUID actorUserId,
            String actorName,
            String summary,
            String previousValue,
            String newValue,
            Map<String, Object> metadata,
            Instant createdAt
    ) {
    }

    public record LeadAssignmentHistoryResponse(
            UUID id,
            UUID leadId,
            UUID previousAssigneeId,
            String previousAssigneeName,
            UUID newAssigneeId,
            String newAssigneeName,
            UUID assignedByUserId,
            String assignedByName,
            Instant createdAt
    ) {
    }

    public record CurrencyPipelineTotal(String currency, BigDecimal amount) {
    }

    public record CrmSummaryResponse(
            long totalCustomers,
            long activeCustomers,
            long totalLeads,
            Map<String, Long> leadsByStatus,
            long wonLeads,
            long lostLeads,
            List<CurrencyPipelineTotal> openPipelineByCurrency,
            BigDecimal conversionRatePercent
    ) {
    }

    public record AssigneeOption(UUID userId, String email, String fullName, String roleCode) {
    }

    public static <T> PageResponse<T> toPageResponse(org.springframework.data.domain.Page<T> page) {
        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }
}
