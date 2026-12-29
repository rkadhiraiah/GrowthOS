package com.growthos.crm.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public interface CrmAnalyticsPort {

    CrmMetrics summarize(UUID tenantId, Instant from, Instant to);

    record CrmMetrics(
            long totalCustomers,
            long activeCustomers,
            long newCustomers,
            long totalLeads,
            Map<String, Long> leadsByStatus,
            long wonLeads,
            long lostLeads,
            Double leadConversionRatePercent,
            Map<String, BigDecimal> openPipelineByCurrency
    ) {}
}
