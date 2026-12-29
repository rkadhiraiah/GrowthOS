package com.growthos.booking.api;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public interface BookingAnalyticsPort {

    BookingMetrics summarize(UUID tenantId, Instant from, Instant to);

    record BookingMetrics(
            long totalBookings,
            long pendingBookings,
            long confirmedBookings,
            long completedBookings,
            long cancelledBookings,
            long noShowBookings,
            Double bookingConversionRatePercent,
            Map<String, Long> confirmedValueMinorByCurrency
    ) {}
}
