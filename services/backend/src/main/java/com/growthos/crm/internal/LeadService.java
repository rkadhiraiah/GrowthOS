package com.growthos.crm.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.identity.api.UserLookupService;
import com.growthos.shared.audit.AuditService;
import com.growthos.shared.tenant.TenantContextHolder;
import com.growthos.shared.web.ConflictException;
import com.growthos.shared.web.PageResponse;
import com.growthos.shared.web.ResourceNotFoundException;
import com.growthos.tenant.api.TenantAuthorizationService;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
public class LeadService {

    private final LeadRepository leadRepository;
    private final CustomerRepository customerRepository;
    private final LeadActivityRepository activityRepository;
    private final LeadAssignmentHistoryRepository assignmentHistoryRepository;
    private final TenantAuthorizationService tenantAuth;
    private final UserLookupService userLookup;
    private final AuditService auditService;

    LeadService(
            LeadRepository leadRepository,
            CustomerRepository customerRepository,
            LeadActivityRepository activityRepository,
            LeadAssignmentHistoryRepository assignmentHistoryRepository,
            TenantAuthorizationService tenantAuth,
            UserLookupService userLookup,
            AuditService auditService
    ) {
        this.leadRepository = leadRepository;
        this.customerRepository = customerRepository;
        this.activityRepository = activityRepository;
        this.assignmentHistoryRepository = assignmentHistoryRepository;
        this.tenantAuth = tenantAuth;
        this.userLookup = userLookup;
        this.auditService = auditService;
    }

    @Transactional
    public CrmDtos.LeadResponse create(
            AuthenticatedUser actor,
            UUID tenantId,
            UUID customerId,
            String title,
            String description,
            String source,
            BigDecimal estimatedValue,
            String currency,
            UUID assignedTo
    ) {
        TenantAuthorizationService.MemberAccess access = tenantAuth.requireActiveMember(actor.userId(), tenantId);
        requireWritePermission(access, tenantId, actor.userId(), "CRM_LEAD_CREATE_DENIED");

        if (assignedTo != null) {
            if (!access.manager()) {
                auditService.recordSecurityEvent(tenantId, "USER", actor.userId().toString(), "LEAD_ASSIGN_DENIED",
                        "LEAD", null, Map.of("role", access.roleCode()));
                throw new AccessDeniedException("Only managers can assign leads.");
            }
            tenantAuth.requireActiveAssignee(tenantId, actor.userId(), assignedTo);
        }

        TenantContextHolder.setTenantId(tenantId);
        try {
            if (customerId != null) {
                validateSameTenantActiveCustomer(tenantId, customerId);
            }
            String safeCurrency = normalizeCurrency(currency);
            Instant now = Instant.now();
            LeadEntity entity = new LeadEntity(
                    UUID.randomUUID(),
                    tenantId,
                    customerId,
                    title.trim(),
                    blankToNull(description),
                    blankToNull(source),
                    estimatedValue,
                    safeCurrency,
                    assignedTo,
                    now
            );
            leadRepository.save(entity);

            recordActivity(tenantId, entity.getId(), LeadActivityType.LEAD_CREATED, actor.userId(),
                    "Lead created: " + entity.getTitle(), null, LeadStatus.NEW.name(), Map.of(), now);

            if (assignedTo != null) {
                assignmentHistoryRepository.save(new LeadAssignmentHistoryEntity(
                        UUID.randomUUID(), tenantId, entity.getId(), null, assignedTo, actor.userId(), now
                ));
                recordActivity(tenantId, entity.getId(), LeadActivityType.ASSIGNEE_CHANGED, actor.userId(),
                        "Lead assigned on creation", null, assignedTo.toString(), Map.of(), now);
            }

            auditService.record(tenantId, "USER", actor.userId().toString(), "LEAD_CREATED", "LEAD",
                    entity.getId().toString(), Map.of("status", entity.getStatus().name()));
            return toResponse(entity);
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional(readOnly = true)
    public CrmDtos.LeadResponse getById(AuthenticatedUser actor, UUID tenantId, UUID leadId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        TenantContextHolder.setTenantId(tenantId);
        try {
            return toResponse(findScoped(tenantId, leadId));
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<CrmDtos.LeadResponse> list(
            AuthenticatedUser actor,
            UUID tenantId,
            String query,
            String statusRaw,
            UUID assigneeId,
            String source,
            int page,
            int size
    ) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        TenantContextHolder.setTenantId(tenantId);
        try {
            LeadStatus statusFilter = (statusRaw == null || statusRaw.isBlank()) ? null : parseStatus(statusRaw);
            Pageable pageable = PageRequest.of(
                    PageResponse.clampPage(page),
                    PageResponse.clampSize(size),
                    Sort.by(Sort.Direction.DESC, "createdAt")
            );
            Specification<LeadEntity> spec = (root, q, cb) -> {
                List<Predicate> predicates = new ArrayList<>();
                predicates.add(cb.equal(root.get("tenantId"), tenantId));
                if (statusFilter != null) {
                    predicates.add(cb.equal(root.get("status"), statusFilter));
                }
                if (assigneeId != null) {
                    predicates.add(cb.equal(root.get("assignedTo"), assigneeId));
                }
                if (source != null && !source.isBlank()) {
                    predicates.add(cb.equal(cb.lower(root.get("source")), source.trim().toLowerCase(Locale.ROOT)));
                }
                if (query != null && !query.isBlank()) {
                    String pattern = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
                    predicates.add(cb.or(
                            cb.like(cb.lower(root.get("title")), pattern),
                            cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pattern),
                            cb.like(cb.lower(cb.coalesce(root.get("source"), "")), pattern)
                    ));
                }
                return cb.and(predicates.toArray(new Predicate[0]));
            };
            Page<CrmDtos.LeadResponse> result = leadRepository.findAll(spec, pageable).map(this::toResponse);
            return CrmDtos.toPageResponse(result);
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional
    public CrmDtos.LeadResponse update(
            AuthenticatedUser actor,
            UUID tenantId,
            UUID leadId,
            UUID customerId,
            String title,
            String description,
            String source,
            BigDecimal estimatedValue,
            String currency
    ) {
        TenantAuthorizationService.MemberAccess access = tenantAuth.requireActiveMember(actor.userId(), tenantId);
        requireWritePermission(access, tenantId, actor.userId(), "CRM_LEAD_UPDATE_DENIED");

        TenantContextHolder.setTenantId(tenantId);
        try {
            LeadEntity entity = findScoped(tenantId, leadId);
            if (entity.getStatus().isClosed()) {
                throw new ConflictException("Closed leads cannot be modified.");
            }
            if (customerId != null && !Objects.equals(customerId, entity.getCustomerId())) {
                validateSameTenantActiveCustomer(tenantId, customerId);
            }
            Instant now = Instant.now();
            entity.updateDetails(
                    customerId,
                    title.trim(),
                    blankToNull(description),
                    blankToNull(source),
                    estimatedValue,
                    normalizeCurrency(currency),
                    now
            );
            leadRepository.save(entity);
            recordActivity(tenantId, entity.getId(), LeadActivityType.LEAD_UPDATED, actor.userId(),
                    "Lead details updated", null, null, Map.of(), now);
            auditService.record(tenantId, "USER", actor.userId().toString(), "LEAD_UPDATED", "LEAD",
                    entity.getId().toString(), Map.of());
            return toResponse(entity);
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional
    public CrmDtos.LeadResponse changeStatus(AuthenticatedUser actor, UUID tenantId, UUID leadId, String statusRaw) {
        TenantAuthorizationService.MemberAccess access = tenantAuth.requireActiveMember(actor.userId(), tenantId);
        requireWritePermission(access, tenantId, actor.userId(), "CRM_LEAD_STATUS_DENIED");

        LeadStatus targetStatus = parseStatus(statusRaw);
        TenantContextHolder.setTenantId(tenantId);
        try {
            LeadEntity entity = findScoped(tenantId, leadId);
            LeadStatus previous = entity.getStatus();
            if (previous == targetStatus) {
                // Idempotent repeated transition: no duplicate activity/audit row (AC-03).
                return toResponse(entity);
            }
            if (!previous.canTransitionTo(targetStatus)) {
                throw new ConflictException("Invalid lead status transition from " + previous + " to " + targetStatus + ".");
            }
            Instant now = Instant.now();
            entity.changeStatus(targetStatus, now);
            leadRepository.save(entity);

            recordActivity(tenantId, entity.getId(), LeadActivityType.STATUS_CHANGED, actor.userId(),
                    "Status changed from " + previous + " to " + targetStatus,
                    previous.name(), targetStatus.name(), Map.of(), now);

            if (targetStatus.isClosed()) {
                recordActivity(tenantId, entity.getId(), LeadActivityType.LEAD_CLOSED, actor.userId(),
                        "Lead closed as " + targetStatus, previous.name(), targetStatus.name(), Map.of(), now);
            }

            auditService.record(tenantId, "USER", actor.userId().toString(), "LEAD_STATUS_CHANGED", "LEAD",
                    entity.getId().toString(), Map.of("from", previous.name(), "to", targetStatus.name()));
            return toResponse(entity);
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional
    public CrmDtos.LeadResponse assign(AuthenticatedUser actor, UUID tenantId, UUID leadId, UUID assigneeUserId) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        if (assigneeUserId != null) {
            tenantAuth.requireActiveAssignee(tenantId, actor.userId(), assigneeUserId);
        }

        TenantContextHolder.setTenantId(tenantId);
        try {
            LeadEntity entity = findScoped(tenantId, leadId);
            if (entity.getStatus().isClosed()) {
                throw new ConflictException("Closed leads cannot be reassigned.");
            }
            UUID previous = entity.getAssignedTo();
            if (Objects.equals(previous, assigneeUserId)) {
                // Idempotent repeated assignment: no duplicate history row (AC-04).
                return toResponse(entity);
            }
            Instant now = Instant.now();
            entity.assignTo(assigneeUserId, now);
            leadRepository.save(entity);

            assignmentHistoryRepository.save(new LeadAssignmentHistoryEntity(
                    UUID.randomUUID(), tenantId, entity.getId(), previous, assigneeUserId, actor.userId(), now
            ));
            recordActivity(tenantId, entity.getId(), LeadActivityType.ASSIGNEE_CHANGED, actor.userId(),
                    assigneeUserId == null ? "Lead unassigned" : "Lead reassigned",
                    previous == null ? null : previous.toString(),
                    assigneeUserId == null ? null : assigneeUserId.toString(),
                    Map.of(), now);
            auditService.record(tenantId, "USER", actor.userId().toString(), "LEAD_ASSIGNED", "LEAD",
                    entity.getId().toString(), Map.of(
                            "previousAssigneeId", previous == null ? "" : previous.toString(),
                            "newAssigneeId", assigneeUserId == null ? "" : assigneeUserId.toString()
                    ));
            return toResponse(entity);
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<CrmDtos.LeadActivityResponse> listActivities(
            AuthenticatedUser actor, UUID tenantId, UUID leadId, int page, int size
    ) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        TenantContextHolder.setTenantId(tenantId);
        try {
            findScoped(tenantId, leadId);
            Pageable pageable = PageRequest.of(PageResponse.clampPage(page), PageResponse.clampSize(size));
            Page<CrmDtos.LeadActivityResponse> result = activityRepository
                    .findByTenantIdAndLeadIdOrderByCreatedAtDesc(tenantId, leadId, pageable)
                    .map(a -> new CrmDtos.LeadActivityResponse(
                            a.getId(), leadId, a.getActivityType().name(), a.getActorUserId(),
                            resolveUserName(a.getActorUserId()), a.getSummary(),
                            a.getPreviousValue(), a.getNewValue(), a.getMetadata(), a.getCreatedAt()
                    ));
            return CrmDtos.toPageResponse(result);
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<CrmDtos.LeadAssignmentHistoryResponse> listAssignments(
            AuthenticatedUser actor, UUID tenantId, UUID leadId, int page, int size
    ) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        TenantContextHolder.setTenantId(tenantId);
        try {
            findScoped(tenantId, leadId);
            Pageable pageable = PageRequest.of(PageResponse.clampPage(page), PageResponse.clampSize(size));
            Page<CrmDtos.LeadAssignmentHistoryResponse> result = assignmentHistoryRepository
                    .findByTenantIdAndLeadIdOrderByCreatedAtDesc(tenantId, leadId, pageable)
                    .map(h -> new CrmDtos.LeadAssignmentHistoryResponse(
                            h.getId(), leadId,
                            h.getPreviousAssigneeId(), resolveUserName(h.getPreviousAssigneeId()),
                            h.getNewAssigneeId(), resolveUserName(h.getNewAssigneeId()),
                            h.getAssignedByUserId(), resolveUserName(h.getAssignedByUserId()),
                            h.getCreatedAt()
                    ));
            return CrmDtos.toPageResponse(result);
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional(readOnly = true)
    public List<CrmDtos.AssigneeOption> listAssignees(AuthenticatedUser actor, UUID tenantId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        return tenantAuth.listActiveMembers(tenantId).stream()
                .map(m -> {
                    var u = userLookup.findById(m.userId()).orElse(null);
                    return new CrmDtos.AssigneeOption(
                            m.userId(),
                            u == null ? "unknown" : u.email(),
                            u == null ? "Unknown" : u.fullName(),
                            m.roleCode()
                    );
                })
                .toList();
    }

    private LeadEntity findScoped(UUID tenantId, UUID leadId) {
        return leadRepository.findByTenantIdAndId(tenantId, leadId)
                .orElseThrow(() -> new ResourceNotFoundException("Lead not found."));
    }

    private void validateSameTenantActiveCustomer(UUID tenantId, UUID customerId) {
        CustomerEntity customer = customerRepository.findByTenantIdAndId(tenantId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found in this business."));
        if (customer.isArchived()) {
            throw new ConflictException("Cannot associate a lead with an archived customer.");
        }
    }

    private void requireWritePermission(TenantAuthorizationService.MemberAccess access, UUID tenantId, UUID actorId, String action) {
        if (!access.canWriteCrm()) {
            auditService.recordSecurityEvent(tenantId, "USER", actorId.toString(), action, "LEAD", null,
                    Map.of("role", access.roleCode()));
            throw new AccessDeniedException("Your role does not have permission to modify leads.");
        }
    }

    private void recordActivity(
            UUID tenantId, UUID leadId, LeadActivityType type, UUID actorId,
            String summary, String previousValue, String newValue, Map<String, Object> metadata, Instant now
    ) {
        activityRepository.save(new LeadActivityEntity(
                UUID.randomUUID(), tenantId, leadId, type, actorId, summary, previousValue, newValue, metadata, now
        ));
    }

    private LeadStatus parseStatus(String raw) {
        try {
            return LeadStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid lead status: " + raw);
        }
    }

    private String normalizeCurrency(String raw) {
        if (raw == null || raw.isBlank()) {
            return "INR";
        }
        String code = raw.trim().toUpperCase(Locale.ROOT);
        if (!code.matches("^[A-Z]{3}$")) {
            throw new IllegalArgumentException("Currency must be a 3-letter ISO code.");
        }
        return code;
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private String resolveUserName(UUID userId) {
        if (userId == null) {
            return null;
        }
        return userLookup.findById(userId).map(UserLookupService.UserSummary::fullName).orElse("Unknown");
    }

    private CrmDtos.LeadResponse toResponse(LeadEntity l) {
        String customerName = null;
        if (l.getCustomerId() != null) {
            customerName = customerRepository.findByTenantIdAndId(l.getTenantId(), l.getCustomerId())
                    .map(c -> c.getLastName() == null ? c.getFirstName() : c.getFirstName() + " " + c.getLastName())
                    .orElse(null);
        }
        return new CrmDtos.LeadResponse(
                l.getId(), l.getTenantId(), l.getCustomerId(), customerName,
                l.getTitle(), l.getDescription(), l.getStatus().name(), l.getSource(),
                l.getEstimatedValue(), l.getCurrency(),
                l.getAssignedTo(), resolveUserName(l.getAssignedTo()),
                l.getCreatedAt(), l.getUpdatedAt(), l.getClosedAt()
        );
    }
}
