package com.growthos.tenant.internal;

import com.growthos.identity.api.AuditQueryService;
import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.identity.api.UserLookupService;
import com.growthos.shared.audit.AuditService;
import com.growthos.shared.tenant.TenantContextHolder;
import com.growthos.shared.web.ConflictException;
import com.growthos.shared.web.ResourceNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
class TenantService {

    private final TenantRepository tenantRepository;
    private final BranchRepository branchRepository;
    private final MembershipRepository membershipRepository;
    private final TenantAccessService accessService;
    private final UserLookupService userLookupService;
    private final AuditService auditService;
    private final AuditQueryService auditQueryService;

    TenantService(
            TenantRepository tenantRepository,
            BranchRepository branchRepository,
            MembershipRepository membershipRepository,
            TenantAccessService accessService,
            UserLookupService userLookupService,
            AuditService auditService,
            AuditQueryService auditQueryService
    ) {
        this.tenantRepository = tenantRepository;
        this.branchRepository = branchRepository;
        this.membershipRepository = membershipRepository;
        this.accessService = accessService;
        this.userLookupService = userLookupService;
        this.auditService = auditService;
        this.auditQueryService = auditQueryService;
    }

    @Transactional(readOnly = true)
    List<TenantSummaryView> listForUser(AuthenticatedUser user) {
        return membershipRepository.findByUserIdAndStatus(user.userId(), "ACTIVE").stream()
                .map(m -> {
                    TenantEntity t = tenantRepository.findById(m.getTenantId())
                            .orElseThrow(() -> new ResourceNotFoundException("Tenant not found."));
                    return new TenantSummaryView(
                            t.getId(),
                            t.getSlug(),
                            t.getName(),
                            t.getDefaultTimezone(),
                            t.getDefaultCurrency(),
                            t.getBusinessCategory(),
                            t.isOnboardingCompleted(),
                            m.getRoleCode().name(),
                            branchRepository.countByTenantId(t.getId())
                    );
                })
                .toList();
    }

    @Transactional
    TenantSummaryView createBusiness(
            AuthenticatedUser owner,
            String name,
            String rawSlug,
            String timezone,
            String currency,
            String businessCategory,
            String defaultBranchName
    ) {
        String slug = normalizeSlug(rawSlug == null || rawSlug.isBlank() ? name : rawSlug);
        if (tenantRepository.existsBySlug(slug)) {
            throw new ConflictException("A business with slug '" + slug + "' already exists.");
        }
        Instant now = Instant.now();
        UUID tenantId = UUID.randomUUID();
        String safeTz = (timezone == null || timezone.isBlank()) ? "Asia/Kolkata" : timezone.trim();
        String safeCurrency = (currency == null || currency.isBlank()) ? "INR" : currency.trim().toUpperCase(Locale.ROOT);
        String safeCategory = (businessCategory == null || businessCategory.isBlank()) ? null : businessCategory.trim();

        TenantEntity tenant = new TenantEntity(tenantId, slug, name.trim(), safeTz, safeCurrency, safeCategory, now);
        tenantRepository.save(tenant);

        TenantContextHolder.setTenantId(tenantId);
        try {
            String branchName = (defaultBranchName == null || defaultBranchName.isBlank()) ? "Main Branch" : defaultBranchName.trim();
            BranchEntity branch = new BranchEntity(UUID.randomUUID(), tenantId, branchName, "HQ", safeTz, null, now);
            branchRepository.save(branch);

            MembershipEntity membership = new MembershipEntity(
                    UUID.randomUUID(), tenantId, owner.userId(), RoleCode.BUSINESS_OWNER, List.of("ALL"), now
            );
            membershipRepository.save(membership);

            auditService.record(tenantId, "USER", owner.userId().toString(), "TENANT_CREATED", "TENANT", tenantId.toString(),
                    Map.of("slug", slug));
            auditService.record(tenantId, "USER", owner.userId().toString(), "BRANCH_CREATED", "BRANCH", branch.getId().toString(),
                    Map.of("code", "HQ"));
            auditService.record(tenantId, "USER", owner.userId().toString(), "MEMBERSHIP_GRANTED", "MEMBERSHIP", membership.getId().toString(),
                    Map.of("targetUserId", owner.userId().toString(), "role", RoleCode.BUSINESS_OWNER.name()));

            return new TenantSummaryView(
                    tenant.getId(), tenant.getSlug(), tenant.getName(), tenant.getDefaultTimezone(),
                    tenant.getDefaultCurrency(), tenant.getBusinessCategory(), tenant.isOnboardingCompleted(),
                    RoleCode.BUSINESS_OWNER.name(), 1L
            );
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional(readOnly = true)
    TenantSummaryView getTenant(AuthenticatedUser user, UUID tenantId) {
        MembershipEntity membership = accessService.requireActiveMembership(user.userId(), tenantId);
        TenantContextHolder.setTenantId(tenantId);
        try {
            TenantEntity t = tenantRepository.findById(tenantId)
                    .orElseThrow(() -> new ResourceNotFoundException("Tenant not found."));
            return new TenantSummaryView(
                    t.getId(), t.getSlug(), t.getName(), t.getDefaultTimezone(),
                    t.getDefaultCurrency(), t.getBusinessCategory(), t.isOnboardingCompleted(),
                    membership.getRoleCode().name(), branchRepository.countByTenantId(tenantId)
            );
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional
    TenantSummaryView updateOnboarding(
            AuthenticatedUser user,
            UUID tenantId,
            String name,
            String timezone,
            String currency,
            String businessCategory,
            boolean completed
    ) {
        MembershipEntity actor = accessService.requireManager(user.userId(), tenantId);
        TenantContextHolder.setTenantId(tenantId);
        try {
            TenantEntity t = tenantRepository.findById(tenantId)
                    .orElseThrow(() -> new ResourceNotFoundException("Tenant not found."));
            t.updateOnboarding(name, timezone, currency, businessCategory, completed, Instant.now());
            tenantRepository.save(t);

            auditService.record(tenantId, "USER", user.userId().toString(), "TENANT_ONBOARDING_UPDATED", "TENANT", tenantId.toString(),
                    Map.of("onboardingCompleted", completed));

            return new TenantSummaryView(
                    t.getId(), t.getSlug(), t.getName(), t.getDefaultTimezone(),
                    t.getDefaultCurrency(), t.getBusinessCategory(), t.isOnboardingCompleted(),
                    actor.getRoleCode().name(), branchRepository.countByTenantId(tenantId)
            );
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional(readOnly = true)
    List<BranchView> listBranches(AuthenticatedUser user, UUID tenantId) {
        accessService.requireActiveMembership(user.userId(), tenantId);
        TenantContextHolder.setTenantId(tenantId);
        try {
            return branchRepository.findByTenantIdOrderByCreatedAtAsc(tenantId).stream()
                    .map(b -> new BranchView(b.getId(), b.getName(), b.getCode(), b.getTimezone(), b.getPhone(), b.isActive()))
                    .toList();
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional
    BranchView createBranch(AuthenticatedUser user, UUID tenantId, String name, String code, String timezone, String phone) {
        accessService.requireManager(user.userId(), tenantId);
        TenantContextHolder.setTenantId(tenantId);
        try {
            String safeCode = code.trim().toUpperCase(Locale.ROOT);
            if (branchRepository.existsByTenantIdAndCode(tenantId, safeCode)) {
                throw new ConflictException("Branch code '" + safeCode + "' already exists for this business.");
            }
            BranchEntity branch = new BranchEntity(
                    UUID.randomUUID(), tenantId, name.trim(), safeCode,
                    (timezone == null || timezone.isBlank()) ? "Asia/Kolkata" : timezone.trim(),
                    (phone == null || phone.isBlank()) ? null : phone.trim(),
                    Instant.now()
            );
            branchRepository.save(branch);
            auditService.record(tenantId, "USER", user.userId().toString(), "BRANCH_CREATED", "BRANCH", branch.getId().toString(),
                    Map.of("code", safeCode));
            return new BranchView(branch.getId(), branch.getName(), branch.getCode(), branch.getTimezone(), branch.getPhone(), branch.isActive());
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional(readOnly = true)
    List<MembershipView> listMemberships(AuthenticatedUser user, UUID tenantId) {
        accessService.requireManager(user.userId(), tenantId);
        TenantContextHolder.setTenantId(tenantId);
        try {
            return membershipRepository.findByTenantIdOrderByCreatedAtAsc(tenantId).stream()
                    .map(this::toMembershipView)
                    .toList();
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional
    MembershipView addMembership(AuthenticatedUser actorUser, UUID tenantId, String email, String roleCodeRaw, List<String> branchScope) {
        MembershipEntity actor = accessService.requireManager(actorUser.userId(), tenantId);
        RoleCode targetRole = parseRole(roleCodeRaw);
        if (!actor.getRoleCode().canAssign(targetRole)) {
            accessService.recordSecurityDenial(tenantId, actorUser.userId(), "PRIVILEGE_ESCALATION_DENIED",
                    Map.of("actorRole", actor.getRoleCode().name(), "targetRole", targetRole.name()));
            throw new AccessDeniedException("You are not authorized to assign role " + targetRole.name() + ".");
        }

        UserLookupService.UserSummary targetUser = userLookupService.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("No registered user found with that email."));

        TenantContextHolder.setTenantId(tenantId);
        try {
            if (membershipRepository.findByTenantIdAndUserId(tenantId, targetUser.id()).isPresent()) {
                throw new ConflictException("User already has a membership record for this business.");
            }
            MembershipEntity membership = new MembershipEntity(
                    UUID.randomUUID(), tenantId, targetUser.id(), targetRole, branchScope, Instant.now()
            );
            membershipRepository.save(membership);
            auditService.record(tenantId, "USER", actorUser.userId().toString(), "MEMBERSHIP_GRANTED", "MEMBERSHIP", membership.getId().toString(),
                    Map.of("targetUserId", targetUser.id().toString(), "role", targetRole.name()));
            return toMembershipView(membership);
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional
    MembershipView updateMembership(
            AuthenticatedUser actorUser,
            UUID tenantId,
            UUID membershipId,
            String newRoleRaw,
            String newStatusRaw,
            List<String> newScope
    ) {
        MembershipEntity actor = accessService.requireManager(actorUser.userId(), tenantId);
        TenantContextHolder.setTenantId(tenantId);
        try {
            MembershipEntity target = membershipRepository.findByTenantIdAndId(tenantId, membershipId)
                    .orElseThrow(() -> new ResourceNotFoundException("Membership not found."));

            if (!actor.getRoleCode().canModify(target.getRoleCode())) {
                accessService.recordSecurityDenial(tenantId, actorUser.userId(), "PRIVILEGE_ESCALATION_DENIED",
                        Map.of("actorRole", actor.getRoleCode().name(), "existingRole", target.getRoleCode().name()));
                throw new AccessDeniedException("You are not authorized to modify this membership.");
            }

            RoleCode newRole = newRoleRaw == null || newRoleRaw.isBlank() ? null : parseRole(newRoleRaw);
            if (newRole != null && !actor.getRoleCode().canAssign(newRole)) {
                accessService.recordSecurityDenial(tenantId, actorUser.userId(), "PRIVILEGE_ESCALATION_DENIED",
                        Map.of("actorRole", actor.getRoleCode().name(), "targetRole", newRole.name()));
                throw new AccessDeniedException("You are not authorized to assign role " + newRole.name() + ".");
            }

            String newStatus = null;
            if (newStatusRaw != null && !newStatusRaw.isBlank()) {
                newStatus = newStatusRaw.trim().toUpperCase(Locale.ROOT);
                if (!"ACTIVE".equals(newStatus) && !"REVOKED".equals(newStatus)) {
                    throw new IllegalArgumentException("Status must be ACTIVE or REVOKED.");
                }
            }

            boolean demotingOrRevokingOwner = target.getRoleCode().isOwner()
                    && "ACTIVE".equals(target.getStatus())
                    && ((newRole != null && !newRole.isOwner()) || "REVOKED".equals(newStatus));
            if (demotingOrRevokingOwner && membershipRepository.countByTenantIdAndRoleCodeAndStatus(tenantId, RoleCode.BUSINESS_OWNER, "ACTIVE") <= 1) {
                throw new ConflictException("Cannot revoke or demote the last active BUSINESS_OWNER.");
            }

            target.update(newRole, newStatus, newScope, Instant.now());
            membershipRepository.save(target);

            auditService.record(tenantId, "USER", actorUser.userId().toString(), "MEMBERSHIP_UPDATED", "MEMBERSHIP", target.getId().toString(),
                    Map.of("role", target.getRoleCode().name(), "status", target.getStatus()));
            return toMembershipView(target);
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional
    TenantSummaryView switchActiveTenant(AuthenticatedUser user, UUID tenantId) {
        TenantSummaryView summary = getTenant(user, tenantId);
        auditService.record(tenantId, "USER", user.userId().toString(), "TENANT_SWITCHED", "TENANT", tenantId.toString(), Map.of());
        return summary;
    }

    @Transactional(readOnly = true)
    List<AuditQueryService.AuditRecordView> listAuditLogs(AuthenticatedUser user, UUID tenantId, int limit) {
        accessService.requireManager(user.userId(), tenantId);
        TenantContextHolder.setTenantId(tenantId);
        try {
            return auditQueryService.findRecentByTenant(tenantId, limit);
        } finally {
            TenantContextHolder.clear();
        }
    }

    private MembershipView toMembershipView(MembershipEntity m) {
        var userOpt = userLookupService.findById(m.getUserId());
        return new MembershipView(
                m.getId(),
                m.getUserId(),
                userOpt.map(UserLookupService.UserSummary::email).orElse("unknown"),
                userOpt.map(UserLookupService.UserSummary::fullName).orElse("Unknown"),
                m.getRoleCode().name(),
                m.getBranchScope(),
                m.getStatus()
        );
    }

    private RoleCode parseRole(String raw) {
        try {
            return RoleCode.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid role code: " + raw);
        }
    }

    private String normalizeSlug(String raw) {
        String slug = raw.trim().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (slug.length() < 2) {
            throw new IllegalArgumentException("Business slug must contain at least 2 alphanumeric characters.");
        }
        return slug.length() > 64 ? slug.substring(0, 64) : slug;
    }

    record TenantSummaryView(
            UUID id,
            String slug,
            String name,
            String defaultTimezone,
            String defaultCurrency,
            String businessCategory,
            boolean onboardingCompleted,
            String role,
            long branchCount
    ) {
    }

    record BranchView(UUID id, String name, String code, String timezone, String phone, boolean active) {
    }

    record MembershipView(
            UUID id,
            UUID userId,
            String email,
            String fullName,
            String roleCode,
            List<String> branchScope,
            String status
    ) {
    }
}
