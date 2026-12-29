package com.growthos.booking.internal;

import com.growthos.booking.api.BookingAnalyticsPort;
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
class DefaultBookingAnalyticsPort implements BookingAnalyticsPort {

    private final JdbcTemplate jdbc;

    DefaultBookingAnalyticsPort(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public BookingMetrics summarize(UUID tenantId, Instant from, Instant to) {
        Timestamp tsFrom = Timestamp.from(from);
        Timestamp tsTo = Timestamp.from(to);

        Map<String, Long> byStatus = new LinkedHashMap<>();
        jdbc.query(
                "SELECT status, COUNT(*) AS cnt FROM bookings WHERE tenant_id = ? AND created_at >= ? AND created_at < ? GROUP BY status",
                rs -> { byStatus.put(rs.getString("status"), rs.getLong("cnt")); },
                tenantId, tsFrom, tsTo
        );
        long pending = byStatus.getOrDefault("PENDING", 0L);
        long confirmed = byStatus.getOrDefault("CONFIRMED", 0L);
        long completed = byStatus.getOrDefault("COMPLETED", 0L);
        long cancelled = byStatus.getOrDefault("CANCELLED", 0L);
        long noShow = byStatus.getOrDefault("NO_SHOW", 0L);
        long total = pending + confirmed + completed + cancelled + noShow;
        Double convRate = total == 0 ? null
                : BigDecimal.valueOf((confirmed + completed) * 100.0).divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP).doubleValue();

        Map<String, Long> revenue = new LinkedHashMap<>();
        jdbc.query(
                """
                SELECT TRIM(currency) AS curr, COALESCE(SUM(price_minor_units), 0) AS total
                FROM bookings
                WHERE tenant_id = ? AND status IN ('CONFIRMED', 'COMPLETED') AND created_at >= ? AND created_at < ?
                GROUP BY TRIM(currency)
                """,
                rs -> { revenue.put(rs.getString("curr"), rs.getLong("total")); },
                tenantId, tsFrom, tsTo
        );

        return new BookingMetrics(total, pending, confirmed, completed, cancelled, noShow, convRate, revenue);
    }
}
