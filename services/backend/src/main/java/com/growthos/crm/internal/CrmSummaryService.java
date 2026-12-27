package com.growthos.crm.internal;

import com.growthos.identity.api.AuthenticatedUser;
import com.growthos.shared.tenant.TenantContextHolder;
import com.growthos.tenant.api.TenantAuthorizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class CrmSummaryService {

    private final CustomerRepository customerRepository;
    private final LeadRepository leadRepository;
    private final TenantAuthorizationService tenantAuth;

    CrmSummaryService(
            CustomerRepository customerRepository,
            LeadRepository leadRepository,
            TenantAuthorizationService tenantAuth
    ) {
        this.customerRepository = customerRepository;
        this.leadRepository = leadRepository;
        this.tenantAuth = tenantAuth;
    }

    @Transactional(readOnly = true)
    public CrmDtos.CrmSummaryResponse summarize(AuthenticatedUser actor, UUID tenantId) {
        tenantAuth.requireActiveMember(actor.userId(), tenantId);
        TenantContextHolder.setTenantId(tenantId);
        try {
            long totalCustomers = customerRepository.countAllByTenant(tenantId);
            long activeCustomers = customerRepository.countActiveByTenant(tenantId);
            long totalLeads = leadRepository.countAllByTenant(tenantId);

            Map<String, Long> leadsByStatus = new LinkedHashMap<>();
            for (LeadStatus status : LeadStatus.values()) {
                leadsByStatus.put(status.name(), 0L);
            }
            for (Object[] row : leadRepository.countByStatusForTenant(tenantId)) {
                LeadStatus status = (LeadStatus) row[0];
                long count = ((Number) row[1]).longValue();
                leadsByStatus.put(status.name(), count);
            }

            long wonLeads = leadsByStatus.getOrDefault(LeadStatus.WON.name(), 0L);
            long lostLeads = leadsByStatus.getOrDefault(LeadStatus.LOST.name(), 0L);
            long closedDenominator = wonLeads + lostLeads;
            BigDecimal conversionRate = closedDenominator == 0
                    ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                    : BigDecimal.valueOf(wonLeads)
                        .multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(closedDenominator), 2, RoundingMode.HALF_UP);

            List<CrmDtos.CurrencyPipelineTotal> pipeline = leadRepository.sumOpenPipelineByCurrency(tenantId).stream()
                    .map(row -> new CrmDtos.CurrencyPipelineTotal(
                            row[0].toString().trim(),
                            (BigDecimal) row[1]
                    ))
                    .toList();

            return new CrmDtos.CrmSummaryResponse(
                    totalCustomers,
                    activeCustomers,
                    totalLeads,
                    leadsByStatus,
                    wonLeads,
                    lostLeads,
                    pipeline,
                    conversionRate
            );
        } finally {
            TenantContextHolder.clear();
        }
    }
}
