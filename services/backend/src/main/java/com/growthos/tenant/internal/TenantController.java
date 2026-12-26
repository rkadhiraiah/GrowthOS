package com.growthos.tenant.internal;

import com.growthos.identity.api.AuditQueryService;
import com.growthos.identity.api.AuthenticatedUser;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tenants")
public class TenantController {

    static final String SESSION_ACTIVE_TENANT = "ACTIVE_TENANT_ID";

    private final TenantService tenantService;

    public TenantController(TenantService tenantService) {
        this.tenantService = tenantService;
    }

    @GetMapping
    public List<TenantService.TenantSummaryView> listMyTenants(Authentication auth) {
        return tenantService.listForUser(currentUser(auth));
    }

    @PostMapping
    public ResponseEntity<TenantService.TenantSummaryView> createBusiness(
            Authentication auth,
            HttpSession session,
            @Valid @RequestBody CreateBusinessRequest request
    ) {
        TenantService.TenantSummaryView created = tenantService.createBusiness(
                currentUser(auth),
                request.name(),
                request.slug(),
                request.defaultTimezone(),
                request.defaultCurrency(),
                request.businessCategory(),
                request.defaultBranchName()
        );
        session.setAttribute(SESSION_ACTIVE_TENANT, created.id());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PostMapping("/switch")
    public TenantService.TenantSummaryView switchTenant(
            Authentication auth,
            HttpSession session,
            @Valid @RequestBody SwitchTenantRequest request
    ) {
        TenantService.TenantSummaryView summary = tenantService.switchActiveTenant(currentUser(auth), request.tenantId());
        session.setAttribute(SESSION_ACTIVE_TENANT, summary.id());
        return summary;
    }

    @GetMapping("/{tenantId}")
    public TenantService.TenantSummaryView getTenant(Authentication auth, @PathVariable UUID tenantId) {
        return tenantService.getTenant(currentUser(auth), tenantId);
    }

    @PatchMapping("/{tenantId}/onboarding")
    public TenantService.TenantSummaryView updateOnboarding(
            Authentication auth,
            @PathVariable UUID tenantId,
            @Valid @RequestBody UpdateOnboardingRequest request
    ) {
        return tenantService.updateOnboarding(
                currentUser(auth),
                tenantId,
                request.name(),
                request.defaultTimezone(),
                request.defaultCurrency(),
                request.businessCategory(),
                request.onboardingCompleted()
        );
    }

    @GetMapping("/{tenantId}/branches")
    public List<TenantService.BranchView> listBranches(Authentication auth, @PathVariable UUID tenantId) {
        return tenantService.listBranches(currentUser(auth), tenantId);
    }

    @PostMapping("/{tenantId}/branches")
    public ResponseEntity<TenantService.BranchView> createBranch(
            Authentication auth,
            @PathVariable UUID tenantId,
            @Valid @RequestBody CreateBranchRequest request
    ) {
        TenantService.BranchView created = tenantService.createBranch(
                currentUser(auth), tenantId, request.name(), request.code(), request.timezone(), request.phone()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{tenantId}/memberships")
    public List<TenantService.MembershipView> listMemberships(Authentication auth, @PathVariable UUID tenantId) {
        return tenantService.listMemberships(currentUser(auth), tenantId);
    }

    @PostMapping("/{tenantId}/memberships")
    public ResponseEntity<TenantService.MembershipView> addMembership(
            Authentication auth,
            @PathVariable UUID tenantId,
            @Valid @RequestBody AddMembershipRequest request
    ) {
        TenantService.MembershipView created = tenantService.addMembership(
                currentUser(auth), tenantId, request.email(), request.roleCode(), request.branchScope()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PatchMapping("/{tenantId}/memberships/{membershipId}")
    public TenantService.MembershipView updateMembership(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID membershipId,
            @Valid @RequestBody UpdateMembershipRequest request
    ) {
        return tenantService.updateMembership(
                currentUser(auth), tenantId, membershipId, request.roleCode(), request.status(), request.branchScope()
        );
    }

    @GetMapping("/{tenantId}/audit-logs")
    public List<AuditQueryService.AuditRecordView> listAuditLogs(
            Authentication auth,
            @PathVariable UUID tenantId,
            @RequestParam(defaultValue = "25") int limit
    ) {
        return tenantService.listAuditLogs(currentUser(auth), tenantId, limit);
    }

    private AuthenticatedUser currentUser(Authentication auth) {
        return (AuthenticatedUser) auth.getPrincipal();
    }

    public record CreateBusinessRequest(
            @NotBlank @Size(min = 2, max = 160) String name,
            @Size(max = 80) String slug,
            @Size(max = 64) String defaultTimezone,
            @Size(min = 3, max = 3) String defaultCurrency,
            @Size(max = 80) String businessCategory,
            @Size(max = 160) String defaultBranchName
    ) {
    }

    public record SwitchTenantRequest(@NotNull UUID tenantId) {
    }

    public record UpdateOnboardingRequest(
            @Size(max = 160) String name,
            @Size(max = 64) String defaultTimezone,
            @Size(min = 3, max = 3) String defaultCurrency,
            @Size(max = 80) String businessCategory,
            boolean onboardingCompleted
    ) {
    }

    public record CreateBranchRequest(
            @NotBlank @Size(min = 2, max = 160) String name,
            @NotBlank @Size(min = 2, max = 40) String code,
            @Size(max = 64) String timezone,
            @Size(max = 24) String phone
    ) {
    }

    public record AddMembershipRequest(
            @NotBlank @Email String email,
            @NotBlank String roleCode,
            List<String> branchScope
    ) {
    }

    public record UpdateMembershipRequest(
            String roleCode,
            String status,
            List<String> branchScope
    ) {
    }
}
