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

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final CustomerNoteRepository noteRepository;
    private final TenantAuthorizationService tenantAuth;
    private final UserLookupService userLookup;
    private final AuditService auditService;

    CustomerService(
            CustomerRepository customerRepository,
            CustomerNoteRepository noteRepository,
            TenantAuthorizationService tenantAuth,
            UserLookupService userLookup,
            AuditService auditService
    ) {
        this.customerRepository = customerRepository;
        this.noteRepository = noteRepository;
        this.tenantAuth = tenantAuth;
        this.userLookup = userLookup;
        this.auditService = auditService;
    }

    @Transactional
    public CrmDtos.CustomerResponse create(
            AuthenticatedUser actor,
            UUID tenantId,
            String firstName,
            String lastName,
            String rawEmail,
            String rawPhone,
            String companyName,
            String source
    ) {
        TenantAuthorizationService.MemberAccess access = tenantAuth.requireActiveMember(actor.userId(), tenantId);
        requireWritePermission(access, tenantId, actor.userId(), "CRM_CUSTOMER_CREATE_DENIED");

        String email = normalizeEmail(rawEmail);
        String phone = normalizePhone(rawPhone);
        ensureNoActiveContactDuplicates(tenantId, email, phone, null);

        TenantContextHolder.setTenantId(tenantId);
        try {
            Instant now = Instant.now();
            CustomerEntity entity = new CustomerEntity(
                    UUID.randomUUID(),
                    tenantId,
                    firstName.trim(),
                    blankToNull(lastName),
                    email,
                    phone,
                    blankToNull(companyName),
                    blankToNull(source),
                    now
            );
            customerRepository.save(entity);
            auditService.record(tenantId, "USER", actor.userId().toString(), "CUSTOMER_CREATED", "CUSTOMER",
                    entity.getId().toString(), Map.of("source", entity.getSource() == null ? "" : entity.getSource()));
            return toResponse(entity);
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional(readOnly = true)
    public CrmDtos.CustomerResponse getById(AuthenticatedUser actor, UUID tenantId, UUID customerId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        TenantContextHolder.setTenantId(tenantId);
        try {
            CustomerEntity entity = findScoped(tenantId, customerId);
            return toResponse(entity);
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<CrmDtos.CustomerResponse> list(
            AuthenticatedUser actor,
            UUID tenantId,
            String query,
            String statusRaw,
            String source,
            int page,
            int size
    ) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        TenantContextHolder.setTenantId(tenantId);
        try {
            CustomerStatus statusFilter = parseStatusFilter(statusRaw);
            Pageable pageable = PageRequest.of(
                    PageResponse.clampPage(page),
                    PageResponse.clampSize(size),
                    Sort.by(Sort.Direction.DESC, "createdAt")
            );
            Specification<CustomerEntity> spec = (root, q, cb) -> {
                List<Predicate> predicates = new ArrayList<>();
                predicates.add(cb.equal(root.get("tenantId"), tenantId));
                if (statusFilter != null) {
                    predicates.add(cb.equal(root.get("status"), statusFilter));
                }
                if (source != null && !source.isBlank()) {
                    predicates.add(cb.equal(cb.lower(root.get("source")), source.trim().toLowerCase(Locale.ROOT)));
                }
                if (query != null && !query.isBlank()) {
                    String pattern = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
                    predicates.add(cb.or(
                            cb.like(cb.lower(root.get("firstName")), pattern),
                            cb.like(cb.lower(cb.coalesce(root.get("lastName"), "")), pattern),
                            cb.like(cb.lower(cb.coalesce(root.get("email"), "")), pattern),
                            cb.like(cb.lower(cb.coalesce(root.get("phone"), "")), pattern),
                            cb.like(cb.lower(cb.coalesce(root.get("companyName"), "")), pattern)
                    ));
                }
                return cb.and(predicates.toArray(new Predicate[0]));
            };
            Page<CrmDtos.CustomerResponse> result = customerRepository.findAll(spec, pageable).map(this::toResponse);
            return CrmDtos.toPageResponse(result);
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional
    public CrmDtos.CustomerResponse update(
            AuthenticatedUser actor,
            UUID tenantId,
            UUID customerId,
            String firstName,
            String lastName,
            String rawEmail,
            String rawPhone,
            String companyName,
            String source
    ) {
        TenantAuthorizationService.MemberAccess access = tenantAuth.requireActiveMember(actor.userId(), tenantId);
        requireWritePermission(access, tenantId, actor.userId(), "CRM_CUSTOMER_UPDATE_DENIED");

        TenantContextHolder.setTenantId(tenantId);
        try {
            CustomerEntity entity = findScoped(tenantId, customerId);
            if (entity.isArchived()) {
                throw new ConflictException("Archived customers cannot be modified.");
            }
            String email = normalizeEmail(rawEmail);
            String phone = normalizePhone(rawPhone);
            ensureNoActiveContactDuplicates(tenantId, email, phone, entity.getId());

            entity.update(
                    firstName.trim(),
                    blankToNull(lastName),
                    email,
                    phone,
                    blankToNull(companyName),
                    blankToNull(source),
                    Instant.now()
            );
            customerRepository.save(entity);
            auditService.record(tenantId, "USER", actor.userId().toString(), "CUSTOMER_UPDATED", "CUSTOMER",
                    entity.getId().toString(), Map.of());
            return toResponse(entity);
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional
    public CrmDtos.CustomerResponse archive(AuthenticatedUser actor, UUID tenantId, UUID customerId) {
        tenantAuth.requireManager(actor.userId(), tenantId);
        TenantContextHolder.setTenantId(tenantId);
        try {
            CustomerEntity entity = findScoped(tenantId, customerId);
            if (entity.isArchived()) {
                return toResponse(entity);
            }
            entity.archive(Instant.now());
            customerRepository.save(entity);
            auditService.record(tenantId, "USER", actor.userId().toString(), "CUSTOMER_ARCHIVED", "CUSTOMER",
                    entity.getId().toString(), Map.of());
            return toResponse(entity);
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional
    public CrmDtos.CustomerNoteResponse addNote(AuthenticatedUser actor, UUID tenantId, UUID customerId, String body) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        TenantContextHolder.setTenantId(tenantId);
        try {
            CustomerEntity customer = findScoped(tenantId, customerId);
            if (customer.isArchived()) {
                throw new ConflictException("Cannot add notes to an archived customer.");
            }
            Instant now = Instant.now();
            CustomerNoteEntity note = new CustomerNoteEntity(
                    UUID.randomUUID(), tenantId, customerId, actor.userId(), body.trim(), now
            );
            noteRepository.save(note);
            auditService.record(tenantId, "USER", actor.userId().toString(), "CUSTOMER_NOTE_CREATED", "CUSTOMER_NOTE",
                    note.getId().toString(), Map.of("customerId", customerId.toString()));
            return toNoteResponse(note);
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<CrmDtos.CustomerNoteResponse> listNotes(
            AuthenticatedUser actor, UUID tenantId, UUID customerId, boolean includeArchived, int page, int size
    ) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        TenantContextHolder.setTenantId(tenantId);
        try {
            findScoped(tenantId, customerId);
            Pageable pageable = PageRequest.of(PageResponse.clampPage(page), PageResponse.clampSize(size));
            Page<CustomerNoteEntity> result = includeArchived
                    ? noteRepository.findByTenantIdAndCustomerIdOrderByCreatedAtDesc(tenantId, customerId, pageable)
                    : noteRepository.findByTenantIdAndCustomerIdAndArchivedAtIsNullOrderByCreatedAtDesc(tenantId, customerId, pageable);
            return CrmDtos.toPageResponse(result.map(this::toNoteResponse));
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional
    public CrmDtos.CustomerNoteResponse editNote(
            AuthenticatedUser actor, UUID tenantId, UUID customerId, UUID noteId, String body
    ) {
        TenantAuthorizationService.MemberAccess access = tenantAuth.requireActiveMember(actor.userId(), tenantId);
        TenantContextHolder.setTenantId(tenantId);
        try {
            findScoped(tenantId, customerId);
            CustomerNoteEntity note = noteRepository.findByTenantIdAndCustomerIdAndId(tenantId, customerId, noteId)
                    .orElseThrow(() -> new ResourceNotFoundException("Customer note not found."));
            if (note.isArchived()) {
                throw new ConflictException("Archived notes cannot be edited.");
            }
            if (!access.manager() && !note.getAuthorUserId().equals(actor.userId())) {
                auditService.recordSecurityEvent(tenantId, "USER", actor.userId().toString(), "NOTE_EDIT_DENIED",
                        "CUSTOMER_NOTE", noteId.toString(), Map.of());
                throw new AccessDeniedException("You can only edit your own notes.");
            }
            note.edit(body.trim(), Instant.now());
            noteRepository.save(note);
            auditService.record(tenantId, "USER", actor.userId().toString(), "CUSTOMER_NOTE_UPDATED", "CUSTOMER_NOTE",
                    note.getId().toString(), Map.of("customerId", customerId.toString()));
            return toNoteResponse(note);
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Transactional
    public CrmDtos.CustomerNoteResponse archiveNote(AuthenticatedUser actor, UUID tenantId, UUID customerId, UUID noteId) {
        TenantAuthorizationService.MemberAccess access = tenantAuth.requireActiveMember(actor.userId(), tenantId);
        TenantContextHolder.setTenantId(tenantId);
        try {
            findScoped(tenantId, customerId);
            CustomerNoteEntity note = noteRepository.findByTenantIdAndCustomerIdAndId(tenantId, customerId, noteId)
                    .orElseThrow(() -> new ResourceNotFoundException("Customer note not found."));
            if (!access.manager() && !note.getAuthorUserId().equals(actor.userId())) {
                auditService.recordSecurityEvent(tenantId, "USER", actor.userId().toString(), "NOTE_ARCHIVE_DENIED",
                        "CUSTOMER_NOTE", noteId.toString(), Map.of());
                throw new AccessDeniedException("You can only archive your own notes.");
            }
            if (!note.isArchived()) {
                note.archive(Instant.now());
                noteRepository.save(note);
                auditService.record(tenantId, "USER", actor.userId().toString(), "CUSTOMER_NOTE_ARCHIVED", "CUSTOMER_NOTE",
                        note.getId().toString(), Map.of("customerId", customerId.toString()));
            }
            return toNoteResponse(note);
        } finally {
            TenantContextHolder.clear();
        }
    }

    CustomerEntity findScoped(UUID tenantId, UUID customerId) {
        return customerRepository.findByTenantIdAndId(tenantId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found."));
    }

    private void requireWritePermission(TenantAuthorizationService.MemberAccess access, UUID tenantId, UUID actorId, String action) {
        if (!access.canWriteCrm()) {
            auditService.recordSecurityEvent(tenantId, "USER", actorId.toString(), action, "CUSTOMER", null,
                    Map.of("role", access.roleCode()));
            throw new AccessDeniedException("Your role does not have permission to modify customers.");
        }
    }

    private void ensureNoActiveContactDuplicates(UUID tenantId, String email, String phone, UUID excludeId) {
        if (email != null && customerRepository.existsActiveEmail(tenantId, email, excludeId)) {
            throw new ConflictException("An active customer with this email already exists.");
        }
        if (phone != null && customerRepository.existsActivePhone(tenantId, phone, excludeId)) {
            throw new ConflictException("An active customer with this phone number already exists.");
        }
    }

    private CustomerStatus parseStatusFilter(String raw) {
        if (raw == null || raw.isBlank()) {
            return CustomerStatus.ACTIVE;
        }
        if ("ALL".equalsIgnoreCase(raw.trim())) {
            return null;
        }
        try {
            return CustomerStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid customer status filter: " + raw);
        }
    }

    private String normalizeEmail(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return raw.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizePhone(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String compact = raw.trim().replaceAll("[\\s\\-()]+", "");
        if (!compact.matches("^\\+?[0-9]{7,15}$")) {
            throw new IllegalArgumentException("Phone number must contain 7 to 15 digits (optional leading +).");
        }
        return compact;
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private CrmDtos.CustomerResponse toResponse(CustomerEntity c) {
        return new CrmDtos.CustomerResponse(
                c.getId(), c.getTenantId(), c.getFirstName(), c.getLastName(), c.getEmail(),
                c.getPhone(), c.getCompanyName(), c.getSource(), c.getStatus().name(),
                c.getCreatedAt(), c.getUpdatedAt(), c.getArchivedAt()
        );
    }

    private CrmDtos.CustomerNoteResponse toNoteResponse(CustomerNoteEntity n) {
        String authorName = userLookup.findById(n.getAuthorUserId())
                .map(UserLookupService.UserSummary::fullName).orElse("Unknown");
        return new CrmDtos.CustomerNoteResponse(
                n.getId(), n.getCustomerId(), n.getAuthorUserId(), authorName,
                n.getBody(), n.getCreatedAt(), n.getUpdatedAt(), n.getArchivedAt()
        );
    }
}
