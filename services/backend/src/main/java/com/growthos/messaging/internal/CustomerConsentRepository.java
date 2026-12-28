package com.growthos.messaging.internal;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface CustomerConsentRepository extends JpaRepository<CustomerConsentEntity, UUID> {

    Optional<CustomerConsentEntity> findFirstByTenantIdAndCustomerIdAndChannelAndCategoryOrderByRecordedAtDesc(
            UUID tenantId, UUID customerId, String channel, String category
    );

    List<CustomerConsentEntity> findByTenantIdAndCustomerIdOrderByRecordedAtDesc(UUID tenantId, UUID customerId);

    Page<CustomerConsentEntity> findByTenantIdOrderByRecordedAtDesc(UUID tenantId, Pageable pageable);

    @Query(value = """
            SELECT COUNT(*) FROM (
                SELECT DISTINCT ON (customer_id, channel, category) suppressed
                FROM customer_consents
                WHERE tenant_id = :tenantId AND category = 'MARKETING'
                ORDER BY customer_id, channel, category, recorded_at DESC
            ) latest WHERE suppressed = TRUE
            """, nativeQuery = true)
    long countSuppressedMarketingContacts(@Param("tenantId") UUID tenantId);
}
