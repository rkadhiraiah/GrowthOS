package com.growthos.messaging.internal;

import com.growthos.messaging.api.MessagingAnalyticsPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
class DefaultMessagingAnalyticsPort implements MessagingAnalyticsPort {

    private final JdbcTemplate jdbc;

    DefaultMessagingAnalyticsPort(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public MessagingMetrics summarize(UUID tenantId, Instant from, Instant to) {
        Timestamp tsFrom = Timestamp.from(from);
        Timestamp tsTo = Timestamp.from(to);

        long totalConv = queryLong("SELECT COUNT(*) FROM conversations WHERE tenant_id = ?", tenantId);
        long openConv = queryLong("SELECT COUNT(*) FROM conversations WHERE tenant_id = ? AND status = 'OPEN'", tenantId);
        long inbound = queryLong("SELECT COUNT(*) FROM messages WHERE tenant_id = ? AND direction = 'INBOUND' AND created_at >= ? AND created_at < ?", tenantId, tsFrom, tsTo);
        long outbound = queryLong("SELECT COUNT(*) FROM messages WHERE tenant_id = ? AND direction = 'OUTBOUND' AND created_at >= ? AND created_at < ?", tenantId, tsFrom, tsTo);
        long delivered = queryLong("SELECT COUNT(*) FROM messages WHERE tenant_id = ? AND status IN ('DELIVERED','READ') AND created_at >= ? AND created_at < ?", tenantId, tsFrom, tsTo);
        long failed = queryLong("SELECT COUNT(*) FROM messages WHERE tenant_id = ? AND status = 'FAILED' AND created_at >= ? AND created_at < ?", tenantId, tsFrom, tsTo);
        long suppressed = queryLong(
                """
                SELECT COUNT(DISTINCT customer_id) FROM (
                    SELECT DISTINCT ON (customer_id) customer_id, suppressed
                    FROM customer_consents
                    WHERE tenant_id = ? AND channel = 'WHATSAPP' AND category = 'MARKETING'
                    ORDER BY customer_id, recorded_at DESC
                ) latest WHERE suppressed = TRUE
                """,
                tenantId
        );

        Map<String, Long> costs = new LinkedHashMap<>();
        jdbc.query(
                "SELECT TRIM(currency) AS curr, COALESCE(SUM(unit_cost_minor), 0) AS total FROM messaging_usage WHERE tenant_id = ? AND recorded_at >= ? AND recorded_at < ? GROUP BY TRIM(currency)",
                rs -> { costs.put(rs.getString("curr"), rs.getLong("total")); },
                tenantId, tsFrom, tsTo
        );

        return new MessagingMetrics(totalConv, openConv, inbound, outbound, delivered, failed, suppressed, costs);
    }

    private long queryLong(String sql, Object... args) {
        Long val = jdbc.queryForObject(sql, Long.class, args);
        return val == null ? 0L : val;
    }
}
