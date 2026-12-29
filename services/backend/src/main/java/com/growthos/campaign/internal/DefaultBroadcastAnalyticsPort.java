package com.growthos.campaign.internal;

import com.growthos.campaign.api.BroadcastAnalyticsPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
class DefaultBroadcastAnalyticsPort implements BroadcastAnalyticsPort {

    private final JdbcTemplate jdbc;

    DefaultBroadcastAnalyticsPort(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public BroadcastMetrics summarize(UUID tenantId, Instant from, Instant to) {
        Timestamp tsFrom = Timestamp.from(from);
        Timestamp tsTo = Timestamp.from(to);

        long totalCampaigns = queryLong("SELECT COUNT(*) FROM broadcast_campaigns WHERE tenant_id = ? AND created_at >= ? AND created_at < ?", tenantId, tsFrom, tsTo);
        long scheduled = queryLong("SELECT COUNT(*) FROM broadcast_campaigns WHERE tenant_id = ? AND status = 'SCHEDULED'", tenantId);
        long completed = queryLong("SELECT COUNT(*) FROM broadcast_campaigns WHERE tenant_id = ? AND status = 'COMPLETED'", tenantId);
        long eligible = queryLong("SELECT COALESCE(SUM(estimated_recipient_count), 0) FROM broadcast_campaigns WHERE tenant_id = ? AND created_at >= ? AND created_at < ?", tenantId, tsFrom, tsTo);
        long sent = queryLong("SELECT COUNT(*) FROM broadcast_recipients WHERE tenant_id = ? AND status IN ('SENT','DELIVERED','READ') AND created_at >= ? AND created_at < ?", tenantId, tsFrom, tsTo);
        long delivered = queryLong("SELECT COUNT(*) FROM broadcast_recipients WHERE tenant_id = ? AND status IN ('DELIVERED','READ') AND created_at >= ? AND created_at < ?", tenantId, tsFrom, tsTo);
        long failed = queryLong("SELECT COUNT(*) FROM broadcast_recipients WHERE tenant_id = ? AND status IN ('FAILED','DEAD_LETTER') AND created_at >= ? AND created_at < ?", tenantId, tsFrom, tsTo);
        long suppressed = queryLong("SELECT COUNT(*) FROM broadcast_recipients WHERE tenant_id = ? AND status = 'SKIPPED_CONSENT_WITHDRAWN' AND created_at >= ? AND created_at < ?", tenantId, tsFrom, tsTo);

        Map<String, Long> costs = new LinkedHashMap<>();
        jdbc.query(
                "SELECT TRIM(currency) AS curr, COALESCE(SUM(estimated_cost_minor), 0) AS total FROM broadcast_campaigns WHERE tenant_id = ? AND created_at >= ? AND created_at < ? GROUP BY TRIM(currency)",
                rs -> { costs.put(rs.getString("curr"), rs.getLong("total")); },
                tenantId, tsFrom, tsTo
        );

        return new BroadcastMetrics(totalCampaigns, scheduled, completed, eligible, sent, delivered, failed, suppressed, costs);
    }

    private long queryLong(String sql, Object... args) {
        Long val = jdbc.queryForObject(sql, Long.class, args);
        return val == null ? 0L : val;
    }
}
