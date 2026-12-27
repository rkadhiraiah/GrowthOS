package com.growthos.crm.api;

import com.growthos.crm.internal.CrmDtos;
import com.growthos.crm.internal.LeadService;
import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.shared.web.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/crm")
public class LeadController {

    private final LeadService leadService;

    public LeadController(LeadService leadService) {
        this.leadService = leadService;
    }

    @PostMapping("/leads")
    public ResponseEntity<CrmDtos.LeadResponse> create(
            Authentication auth,
            @PathVariable UUID tenantId,
            @Valid @RequestBody CreateLeadRequest request
    ) {
        CrmDtos.LeadResponse created = leadService.create(
                currentUser(auth), tenantId,
                request.customerId(), request.title(), request.description(),
                request.source(), request.estimatedValue(), request.currency(), request.assignedTo()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/leads")
    public PageResponse<CrmDtos.LeadResponse> list(
            Authentication auth,
            @PathVariable UUID tenantId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID assigneeId,
            @RequestParam(required = false) String source,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return leadService.list(currentUser(auth), tenantId, q, status, assigneeId, source, page, size);
    }

    @GetMapping("/leads/{leadId}")
    public CrmDtos.LeadResponse getById(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID leadId
    ) {
        return leadService.getById(currentUser(auth), tenantId, leadId);
    }

    @PatchMapping("/leads/{leadId}")
    public CrmDtos.LeadResponse update(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID leadId,
            @Valid @RequestBody UpdateLeadRequest request
    ) {
        return leadService.update(
                currentUser(auth), tenantId, leadId,
                request.customerId(), request.title(), request.description(),
                request.source(), request.estimatedValue(), request.currency()
        );
    }

    @PatchMapping("/leads/{leadId}/status")
    public CrmDtos.LeadResponse changeStatus(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID leadId,
            @Valid @RequestBody StatusRequest request
    ) {
        return leadService.changeStatus(currentUser(auth), tenantId, leadId, request.status());
    }

    @PatchMapping("/leads/{leadId}/assign")
    public CrmDtos.LeadResponse assign(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID leadId,
            @RequestBody AssignRequest request
    ) {
        return leadService.assign(currentUser(auth), tenantId, leadId, request.assigneeUserId());
    }

    @GetMapping("/leads/{leadId}/activities")
    public PageResponse<CrmDtos.LeadActivityResponse> listActivities(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID leadId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return leadService.listActivities(currentUser(auth), tenantId, leadId, page, size);
    }

    @GetMapping("/leads/{leadId}/assignments")
    public PageResponse<CrmDtos.LeadAssignmentHistoryResponse> listAssignments(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID leadId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return leadService.listAssignments(currentUser(auth), tenantId, leadId, page, size);
    }

    @GetMapping("/assignees")
    public List<CrmDtos.AssigneeOption> listAssignees(Authentication auth, @PathVariable UUID tenantId) {
        return leadService.listAssignees(currentUser(auth), tenantId);
    }

    private AuthenticatedUser currentUser(Authentication auth) {
        return (AuthenticatedUser) auth.getPrincipal();
    }

    public record CreateLeadRequest(
            UUID customerId,
            @NotBlank @Size(min = 2, max = 200) String title,
            @Size(max = 5000) String description,
            @Size(max = 80) String source,
            @DecimalMin("0.00") BigDecimal estimatedValue,
            @Size(min = 3, max = 3) String currency,
            UUID assignedTo
    ) {
    }

    public record UpdateLeadRequest(
            UUID customerId,
            @NotBlank @Size(min = 2, max = 200) String title,
            @Size(max = 5000) String description,
            @Size(max = 80) String source,
            @DecimalMin("0.00") BigDecimal estimatedValue,
            @Size(min = 3, max = 3) String currency
    ) {
    }

    public record StatusRequest(@NotBlank String status) {
    }

    public record AssignRequest(UUID assigneeUserId) {
    }
}
