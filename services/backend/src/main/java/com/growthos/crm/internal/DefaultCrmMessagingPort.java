package com.growthos.crm.internal;

import com.growthos.crm.api.CrmMessagingPort;
import com.growthos.shared.util.PhoneNormalizer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
class DefaultCrmMessagingPort implements CrmMessagingPort {

    private final CustomerRepository customerRepository;
    private final LeadRepository leadRepository;

    DefaultCrmMessagingPort(CustomerRepository customerRepository, LeadRepository leadRepository) {
        this.customerRepository = customerRepository;
        this.leadRepository = leadRepository;
    }

    @Override
    @Transactional
    public CustomerMatch findOrCreateCustomerByPhone(
            UUID tenantId,
            String rawPhone,
            String profileName,
            String source
    ) {
        String phone = PhoneNormalizer.normalize(rawPhone);
        if (phone == null) {
            throw new IllegalArgumentException("Inbound sender phone is required.");
        }

        Optional<CustomerEntity> existing = customerRepository.findActiveByTenantIdAndPhone(tenantId, phone);
        if (existing.isPresent()) {
            CustomerEntity c = existing.get();
            return new CustomerMatch(c.getId(), false, fullNameOf(c), c.getEmail(), c.getPhone(), c.getStatus().name());
        }

        String safeName = (profileName == null || profileName.isBlank()) ? "WhatsApp Customer" : profileName.trim();
        String[] parts = safeName.split("\\s+", 2);
        String first = parts[0].length() > 100 ? parts[0].substring(0, 100) : parts[0];
        String last = parts.length > 1 ? (parts[1].length() > 100 ? parts[1].substring(0, 100) : parts[1]) : null;

        Instant now = Instant.now();
        CustomerEntity created = new CustomerEntity(
                UUID.randomUUID(), tenantId, first, last, null, phone, null,
                (source == null || source.isBlank()) ? "WhatsApp" : source.trim(), now
        );
        customerRepository.save(created);
        return new CustomerMatch(created.getId(), true, fullNameOf(created), created.getEmail(), created.getPhone(), created.getStatus().name());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CustomerMatch> findCustomer(UUID tenantId, UUID customerId) {
        return customerRepository.findByTenantIdAndId(tenantId, customerId)
                .map(c -> new CustomerMatch(c.getId(), false, fullNameOf(c), c.getEmail(), c.getPhone(), c.getStatus().name()));
    }

    @Override
    @Transactional
    public UUID createLeadFromInbound(UUID tenantId, UUID customerId, String title, String description, String source) {
        Instant now = Instant.now();
        String safeTitle = title.length() > 200 ? title.substring(0, 200) : title;
        LeadEntity lead = new LeadEntity(
                UUID.randomUUID(), tenantId, customerId, safeTitle, description,
                (source == null || source.isBlank()) ? "WhatsApp" : source.trim(),
                null, "INR", null, now
        );
        leadRepository.save(lead);
        return lead.getId();
    }

    private String fullNameOf(CustomerEntity c) {
        return c.getLastName() == null ? c.getFirstName() : c.getFirstName() + " " + c.getLastName();
    }
}
