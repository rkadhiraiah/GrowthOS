package com.growthos.crm.api;

import java.util.Optional;
import java.util.UUID;

/**
 * Public CRM integration port exposed to Messaging via Spring Modulith NamedInterface("api").
 * Messaging must never access CRM JPA repositories directly.
 */
public interface CrmMessagingPort {

    CustomerMatch findOrCreateCustomerByPhone(
            UUID tenantId,
            String normalizedPhone,
            String profileName,
            String source
    );

    Optional<CustomerMatch> findCustomer(UUID tenantId, UUID customerId);

    UUID createLeadFromInbound(
            UUID tenantId,
            UUID customerId,
            String title,
            String description,
            String source
    );

    record CustomerMatch(
            UUID customerId,
            boolean created,
            String fullName,
            String email,
            String phone,
            String status
    ) {
    }
}
