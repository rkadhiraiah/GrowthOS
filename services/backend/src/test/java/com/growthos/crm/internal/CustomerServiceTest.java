package com.growthos.crm.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.identity.api.UserLookupService;
import com.growthos.shared.audit.AuditService;
import com.growthos.shared.web.ConflictException;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CustomerServiceTest {

    private final CustomerRepository customerRepository = mock(CustomerRepository.class);
    private final CustomerNoteRepository noteRepository = mock(CustomerNoteRepository.class);
    private final TenantAuthorizationService tenantAuth = mock(TenantAuthorizationService.class);
    private final UserLookupService userLookup = mock(UserLookupService.class);
    private final AuditService auditService = mock(AuditService.class);
    private final CustomerService service = new CustomerService(customerRepository, noteRepository, tenantAuth, userLookup, auditService);

    private final UUID tenantId = UUID.randomUUID();
    private final AuthenticatedUser owner = new AuthenticatedUser(UUID.randomUUID(), "owner@test.in", "Owner");

    @Test
    void normalizesEmailAndPhoneOnCreateAndAudits() {
        when(tenantAuth.requireActiveMember(owner.userId(), tenantId))
                .thenReturn(new TenantAuthorizationService.MemberAccess(owner.userId(), tenantId, "BUSINESS_OWNER", true, true, true));
        when(customerRepository.existsActiveEmail(eq(tenantId), eq("priya@example.com"), any())).thenReturn(false);
        when(customerRepository.existsActivePhone(eq(tenantId), eq("+919876543210"), any())).thenReturn(false);

        CrmDtos.CustomerResponse res = service.create(
                owner, tenantId, " Priya ", " Rao ", "PRIYA@Example.com ", "+91 98765-43210", "Acme Clinic", "Instagram"
        );

        assertThat(res.firstName()).isEqualTo("Priya");
        assertThat(res.email()).isEqualTo("priya@example.com");
        assertThat(res.phone()).isEqualTo("+919876543210");
        assertThat(res.status()).isEqualTo("ACTIVE");
        verify(auditService).record(eq(tenantId), eq("USER"), eq(owner.userId().toString()),
                eq("CUSTOMER_CREATED"), eq("CUSTOMER"), eq(res.id().toString()), any());
    }

    @Test
    void rejectsInvalidPhoneFormat() {
        when(tenantAuth.requireActiveMember(owner.userId(), tenantId))
                .thenReturn(new TenantAuthorizationService.MemberAccess(owner.userId(), tenantId, "BUSINESS_OWNER", true, true, true));

        assertThatThrownBy(() -> service.create(owner, tenantId, "Bad", null, null, "abc-12", null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Phone number");
    }

    @Test
    void blocksSupportAgentFromCreatingCustomer() {
        when(tenantAuth.requireActiveMember(owner.userId(), tenantId))
                .thenReturn(new TenantAuthorizationService.MemberAccess(owner.userId(), tenantId, "SUPPORT_AGENT", false, false, false));

        assertThatThrownBy(() -> service.create(owner, tenantId, "A", null, null, null, null, null))
                .isInstanceOf(AccessDeniedException.class);
        verify(auditService).recordSecurityEvent(eq(tenantId), eq("USER"), eq(owner.userId().toString()),
                eq("CRM_CUSTOMER_CREATE_DENIED"), eq("CUSTOMER"), any(), any());
    }

    @Test
    void rejectsEditingArchivedCustomer() {
        UUID customerId = UUID.randomUUID();
        CustomerEntity archived = new CustomerEntity(customerId, tenantId, "Old", null, null, null, null, null, Instant.now());
        archived.archive(Instant.now());

        when(tenantAuth.requireActiveMember(owner.userId(), tenantId))
                .thenReturn(new TenantAuthorizationService.MemberAccess(owner.userId(), tenantId, "BUSINESS_OWNER", true, true, true));
        when(customerRepository.findByTenantIdAndId(tenantId, customerId)).thenReturn(Optional.of(archived));

        assertThatThrownBy(() -> service.update(owner, tenantId, customerId, "New", null, null, null, null, null))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Archived");
    }
}
