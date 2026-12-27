package com.growthos.crm.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.identity.api.UserLookupService;
import com.growthos.shared.audit.AuditService;
import com.growthos.shared.web.ConflictException;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LeadServiceTest {

    private final LeadRepository leadRepository = mock(LeadRepository.class);
    private final CustomerRepository customerRepository = mock(CustomerRepository.class);
    private final LeadActivityRepository activityRepository = mock(LeadActivityRepository.class);
    private final LeadAssignmentHistoryRepository historyRepository = mock(LeadAssignmentHistoryRepository.class);
    private final TenantAuthorizationService tenantAuth = mock(TenantAuthorizationService.class);
    private final UserLookupService userLookup = mock(UserLookupService.class);
    private final AuditService auditService = mock(AuditService.class);
    private final LeadService service = new LeadService(
            leadRepository, customerRepository, activityRepository, historyRepository, tenantAuth, userLookup, auditService
    );

    private final UUID tenantId = UUID.randomUUID();
    private final AuthenticatedUser sales = new AuthenticatedUser(UUID.randomUUID(), "sales@test.in", "Sales");

    @Test
    void rejectsInvalidStatusTransitionWithConflict() {
        UUID leadId = UUID.randomUUID();
        LeadEntity lead = new LeadEntity(leadId, tenantId, null, "Package", null, "Web", BigDecimal.TEN, "INR", null, Instant.now());
        when(tenantAuth.requireActiveMember(sales.userId(), tenantId))
                .thenReturn(new TenantAuthorizationService.MemberAccess(sales.userId(), tenantId, "SALES_AGENT", false, false, true));
        when(leadRepository.findByTenantIdAndId(tenantId, leadId)).thenReturn(Optional.of(lead));

        assertThatThrownBy(() -> service.changeStatus(sales, tenantId, leadId, "WON"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Invalid lead status transition");
    }

    @Test
    void repeatingIdenticalStatusCreatesNoDuplicateActivity() {
        UUID leadId = UUID.randomUUID();
        LeadEntity lead = new LeadEntity(leadId, tenantId, null, "Package", null, "Web", BigDecimal.TEN, "INR", null, Instant.now());
        when(tenantAuth.requireActiveMember(sales.userId(), tenantId))
                .thenReturn(new TenantAuthorizationService.MemberAccess(sales.userId(), tenantId, "SALES_AGENT", false, false, true));
        when(leadRepository.findByTenantIdAndId(tenantId, leadId)).thenReturn(Optional.of(lead));

        CrmDtos.LeadResponse res = service.changeStatus(sales, tenantId, leadId, "NEW");
        assertThat(res.status()).isEqualTo("NEW");
        verify(activityRepository, never()).save(any());
        verify(auditService, never()).record(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void repeatingIdenticalAssignmentCreatesNoDuplicateHistory() {
        UUID leadId = UUID.randomUUID();
        UUID assigneeId = UUID.randomUUID();
        LeadEntity lead = new LeadEntity(leadId, tenantId, null, "Package", null, "Web", BigDecimal.TEN, "INR", assigneeId, Instant.now());
        when(tenantAuth.requireManager(sales.userId(), tenantId))
                .thenReturn(new TenantAuthorizationService.MemberAccess(sales.userId(), tenantId, "BUSINESS_OWNER", true, true, true));
        when(leadRepository.findByTenantIdAndId(tenantId, leadId)).thenReturn(Optional.of(lead));

        CrmDtos.LeadResponse res = service.assign(sales, tenantId, leadId, assigneeId);
        assertThat(res.assignedTo()).isEqualTo(assigneeId);
        verify(historyRepository, never()).save(any());
    }

    @Test
    void blocksSalesAgentFromAssigningLeadOnCreation() {
        when(tenantAuth.requireActiveMember(sales.userId(), tenantId))
                .thenReturn(new TenantAuthorizationService.MemberAccess(sales.userId(), tenantId, "SALES_AGENT", false, false, true));

        assertThatThrownBy(() -> service.create(sales, tenantId, null, "Title", null, null, null, "INR", UUID.randomUUID()))
                .isInstanceOf(AccessDeniedException.class);
    }
}
