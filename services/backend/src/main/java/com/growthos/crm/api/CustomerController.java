package com.growthos.crm.api;

import com.growthos.crm.internal.CrmDtos;
import com.growthos.crm.internal.CustomerService;
import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.shared.web.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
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

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/crm/customers")
public class CustomerController {

    private final CustomerService customerService;

    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @PostMapping
    public ResponseEntity<CrmDtos.CustomerResponse> create(
            Authentication auth,
            @PathVariable UUID tenantId,
            @Valid @RequestBody CustomerRequest request
    ) {
        CrmDtos.CustomerResponse created = customerService.create(
                currentUser(auth), tenantId,
                request.firstName(), request.lastName(), request.email(),
                request.phone(), request.companyName(), request.source()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    public PageResponse<CrmDtos.CustomerResponse> list(
            Authentication auth,
            @PathVariable UUID tenantId,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "ACTIVE") String status,
            @RequestParam(required = false) String source,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return customerService.list(currentUser(auth), tenantId, q, status, source, page, size);
    }

    @GetMapping("/{customerId}")
    public CrmDtos.CustomerResponse getById(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID customerId
    ) {
        return customerService.getById(currentUser(auth), tenantId, customerId);
    }

    @PatchMapping("/{customerId}")
    public CrmDtos.CustomerResponse update(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID customerId,
            @Valid @RequestBody CustomerRequest request
    ) {
        return customerService.update(
                currentUser(auth), tenantId, customerId,
                request.firstName(), request.lastName(), request.email(),
                request.phone(), request.companyName(), request.source()
        );
    }

    @PostMapping("/{customerId}/archive")
    public CrmDtos.CustomerResponse archive(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID customerId
    ) {
        return customerService.archive(currentUser(auth), tenantId, customerId);
    }

    @PostMapping("/{customerId}/notes")
    public ResponseEntity<CrmDtos.CustomerNoteResponse> addNote(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID customerId,
            @Valid @RequestBody NoteRequest request
    ) {
        CrmDtos.CustomerNoteResponse created = customerService.addNote(currentUser(auth), tenantId, customerId, request.body());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{customerId}/notes")
    public PageResponse<CrmDtos.CustomerNoteResponse> listNotes(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID customerId,
            @RequestParam(defaultValue = "false") boolean includeArchived,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return customerService.listNotes(currentUser(auth), tenantId, customerId, includeArchived, page, size);
    }

    @PatchMapping("/{customerId}/notes/{noteId}")
    public CrmDtos.CustomerNoteResponse editNote(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID customerId,
            @PathVariable UUID noteId,
            @Valid @RequestBody NoteRequest request
    ) {
        return customerService.editNote(currentUser(auth), tenantId, customerId, noteId, request.body());
    }

    @PostMapping("/{customerId}/notes/{noteId}/archive")
    public CrmDtos.CustomerNoteResponse archiveNote(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID customerId,
            @PathVariable UUID noteId
    ) {
        return customerService.archiveNote(currentUser(auth), tenantId, customerId, noteId);
    }

    private AuthenticatedUser currentUser(Authentication auth) {
        return (AuthenticatedUser) auth.getPrincipal();
    }

    public record CustomerRequest(
            @NotBlank @Size(min = 1, max = 100) String firstName,
            @Size(max = 100) String lastName,
            @Email @Size(max = 255) String email,
            @Size(max = 32) String phone,
            @Size(max = 160) String companyName,
            @Size(max = 80) String source
    ) {
    }

    public record NoteRequest(@NotBlank @Size(min = 1, max = 4000) String body) {
    }
}
