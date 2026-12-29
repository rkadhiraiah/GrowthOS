package com.growthos.crm.internal;

import com.growthos.crm.api.CrmAudiencePort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
class DefaultCrmAudiencePort implements CrmAudiencePort {

    private final CustomerRepository customerRepository;
    private final LeadRepository leadRepository;

    DefaultCrmAudiencePort(CustomerRepository customerRepository, LeadRepository leadRepository) {
        this.customerRepository = customerRepository;
        this.leadRepository = leadRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AudienceCandidate> findCandidates(UUID tenantId, SegmentFilter filter) {
        String custStatus = filter.customerStatus() == null || filter.customerStatus().isBlank()
                ? "ACTIVE" : filter.customerStatus().trim().toUpperCase(Locale.ROOT);
        String custSource = blankToNull(filter.customerSource());
        String leadStatus = blankToNull(filter.leadStatus());
        String leadSource = blankToNull(filter.leadSource());

        Set<UUID> leadMatchedCustomerIds = null;
        if (leadStatus != null || leadSource != null) {
            leadMatchedCustomerIds = leadRepository.findAll().stream()
                    .filter(l -> l.getTenantId().equals(tenantId) && l.getCustomerId() != null)
                    .filter(l -> leadStatus == null || l.getStatus().name().equalsIgnoreCase(leadStatus))
                    .filter(l -> leadSource == null || (l.getSource() != null && l.getSource().equalsIgnoreCase(leadSource)))
                    .map(LeadEntity::getCustomerId)
                    .collect(Collectors.toSet());
        }

        final Set<UUID> requiredIds = leadMatchedCustomerIds;
        return customerRepository.findAll().stream()
                .filter(c -> c.getTenantId().equals(tenantId))
                .filter(c -> "ALL".equals(custStatus) || c.getStatus().name().equalsIgnoreCase(custStatus))
                .filter(c -> custSource == null || (c.getSource() != null && c.getSource().equalsIgnoreCase(custSource)))
                .filter(c -> filter.createdAfter() == null || !c.getCreatedAt().isBefore(filter.createdAfter()))
                .filter(c -> filter.createdBefore() == null || !c.getCreatedAt().isAfter(filter.createdBefore()))
                .filter(c -> requiredIds == null || requiredIds.contains(c.getId()))
                .map(c -> new AudienceCandidate(
                        c.getId(),
                        (c.getFirstName() + (c.getLastName() == null ? "" : " " + c.getLastName())).trim(),
                        c.getPhone(),
                        c.getStatus().name(),
                        c.getSource(),
                        c.getCreatedAt()
                ))
                .toList();
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
