package com.growthos.crm.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface LeadRepository extends JpaRepository<LeadEntity, UUID>, JpaSpecificationExecutor<LeadEntity> {

    Optional<LeadEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    @Query("SELECT COUNT(l) FROM LeadEntity l WHERE l.tenantId = :tenantId")
    long countAllByTenant(@Param("tenantId") UUID tenantId);

    @Query("SELECT l.status, COUNT(l) FROM LeadEntity l WHERE l.tenantId = :tenantId GROUP BY l.status")
    List<Object[]> countByStatusForTenant(@Param("tenantId") UUID tenantId);

    @Query("SELECT l.currency, COALESCE(SUM(l.estimatedValue), 0) FROM LeadEntity l " +
            "WHERE l.tenantId = :tenantId AND l.status NOT IN (com.growthos.crm.internal.LeadStatus.WON, com.growthos.crm.internal.LeadStatus.LOST) AND l.estimatedValue IS NOT NULL " +
            "GROUP BY l.currency ORDER BY l.currency")
    List<Object[]> sumOpenPipelineByCurrency(@Param("tenantId") UUID tenantId);

    interface CurrencyTotal {
        String currency();
        BigDecimal total();
    }
}
