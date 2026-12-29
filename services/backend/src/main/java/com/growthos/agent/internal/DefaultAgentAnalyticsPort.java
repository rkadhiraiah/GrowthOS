package com.growthos.agent.internal;

import com.growthos.agent.api.AgentAnalyticsPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
class DefaultAgentAnalyticsPort implements AgentAnalyticsPort {

    private final JdbcTemplate jdbc;

    DefaultAgentAnalyticsPort(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public AgentMetrics summarize(UUID tenantId, Instant from, Instant to) {
        Timestamp tsFrom = Timestamp.from(from);
        Timestamp tsTo = Timestamp.from(to);

        long totalExec = queryLong("SELECT COUNT(*) FROM agent_executions WHERE tenant_id = ? AND created_at >= ? AND created_at < ?", tenantId, tsFrom, tsTo);
        long succeeded = queryLong("SELECT COUNT(*) FROM agent_executions WHERE tenant_id = ? AND status = 'COMPLETED' AND created_at >= ? AND created_at < ?", tenantId, tsFrom, tsTo);
        long failed = queryLong("SELECT COUNT(*) FROM agent_executions WHERE tenant_id = ? AND status = 'FAILED' AND created_at >= ? AND created_at < ?", tenantId, tsFrom, tsTo);
        long pendingApp = queryLong("SELECT COUNT(*) FROM agent_approvals WHERE tenant_id = ? AND status = 'PENDING'", tenantId);
        long approvedApp = queryLong("SELECT COUNT(*) FROM agent_approvals WHERE tenant_id = ? AND status = 'APPROVED' AND created_at >= ? AND created_at < ?", tenantId, tsFrom, tsTo);
        long rejectedApp = queryLong("SELECT COUNT(*) FROM agent_approvals WHERE tenant_id = ? AND status = 'REJECTED' AND created_at >= ? AND created_at < ?", tenantId, tsFrom, tsTo);
        long toolCalls = queryLong("SELECT COUNT(*) FROM agent_tool_calls WHERE tenant_id = ? AND created_at >= ? AND created_at < ?", tenantId, tsFrom, tsTo);
        long tokens = queryLong("SELECT COALESCE(SUM(total_tokens), 0) FROM agent_executions WHERE tenant_id = ? AND created_at >= ? AND created_at < ?", tenantId, tsFrom, tsTo);

        Map<String, Long> costs = new LinkedHashMap<>();
        jdbc.query(
                "SELECT TRIM(currency) AS curr, COALESCE(SUM(estimated_cost_micros), 0) AS total FROM agent_usage WHERE tenant_id = ? AND recorded_at >= ? AND recorded_at < ? GROUP BY TRIM(currency)",
                rs -> { costs.put(rs.getString("curr"), rs.getLong("total")); },
                tenantId, tsFrom, tsTo
        );

        return new AgentMetrics(totalExec, succeeded, failed, pendingApp, approvedApp, rejectedApp, toolCalls, tokens, costs);
    }

    private long queryLong(String sql, Object... args) {
        Long val = jdbc.queryForObject(sql, Long.class, args);
        return val == null ? 0L : val;
    }
}
