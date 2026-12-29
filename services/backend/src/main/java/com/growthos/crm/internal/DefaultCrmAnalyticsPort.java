package com.growthos.crm.internal;

import com.growthos.crm.api.CrmAnalyticsPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
class DefaultCrmAnalyticsPort implements CrmAnalyticsPort {

    private final JdbcTemplate jdbc;

    DefaultCrmAnalyticsPort(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public CrmMetrics summarize(UUID tenantId, Instant from, Instant to) {
        Timestamp tsFrom = Timestamp.from(from);
        Timestamp tsTo = Timestamp.from(to);

        long totalCustomers = queryLong("SELECT COUNT(*) FROM customers WHERE tenant_id = ?", tenantId);
        long activeCustomers = queryLong("SELECT COUNT(*) FROM customers WHERE tenant_id = ? AND status = 'ACTIVE'", tenantId);
        long newCustomers = queryLong(
                "SELECT COUNT(*) FROM customers WHERE tenant_id = ? AND created_at >= ? AND created_at < ?",
                tenantId, tsFrom, tsTo
        );

        Map<String, Long> byStatus = new LinkedHashMap<>();
        jdbc.query(
                "SELECT status, COUNT(*) AS cnt FROM leads WHERE tenant_id = ? AND created_at >= ? AND created_at < ? GROUP BY status",
                rs -> { byStatus.put(rs.getString("status"), rs.getLong("cnt")); },
                tenantId, tsFrom, tsTo
        );
        long totalLeads = byStatus.values().stream().mapToLong(Long::longValue).sum();
        long wonLeads = byStatus.getOrDefault("WON", 0L);
        long lostLeads = byStatus.getOrDefault("LOST", 0L);
        Double convRate = totalLeads == 0 ? null
                : BigDecimal.valueOf(wonLeads * 100.0).divide(BigDecimal.valueOf(totalLeads), 2, RoundingMode.HALF_UP).doubleValue();

        Map<String, BigDecimal> pipeline = new LinkedHashMap<>();
        jdbc.query(
                """
                SELECT TRIM(currency) AS curr, COALESCE(SUM(estimated_value), 0) AS total
                FROM leads
                WHERE tenant_id = ? AND status NOT IN ('WON', 'LOST') AND estimated_value IS NOT NULL
                GROUP BY TRIM(currency)
                """,
                rs -> { pipeline.put(rs.getString("curr"), rs.getBigDecimal("total")); },
                tenantId
        );

        return new CrmMetrics(totalCustomers, activeCustomers, newCustomers, totalLeads, byStatus, wonLeads, lostLeads, convRate, pipeline);
    }

    private long queryLong(String sql, Object... args) {
        Long val = jdbc.queryForObject(sql, Long.class, args);
        return val == null ? 0L : val;
    }
}
