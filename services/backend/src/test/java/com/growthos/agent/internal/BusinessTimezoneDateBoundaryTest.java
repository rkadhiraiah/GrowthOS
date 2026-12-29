package com.growthos.agent.internal;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Deterministic clock-based regression test for midnight-IST vs UTC date boundaries.
 */
class BusinessTimezoneDateBoundaryTest {

    @Test
    void mockModelProviderResolvesTomorrowInBusinessTimezoneUsingFixedClock() {
        // 2026-12-29T18:40:00Z equals 2026-12-30T00:10:00+05:30 (Asia/Kolkata).
        Instant instant = Instant.parse("2026-12-29T18:40:00Z");
        Clock istClock = Clock.fixed(instant, ZoneId.of("Asia/Kolkata"));
        Clock utcClock = Clock.fixed(instant, ZoneId.of("UTC"));

        LocalDate istToday = LocalDate.now(istClock);
        LocalDate utcToday = LocalDate.now(utcClock);
        assertThat(istToday).isEqualTo(LocalDate.of(2026, 12, 30));
        assertThat(utcToday).isEqualTo(LocalDate.of(2026, 12, 29));

        MockModelProvider provider = new MockModelProvider();
        var istDecision = provider.analyzeBookingRequest("I need a haircut appointment tomorrow evening.", istToday);
        var utcDecision = provider.analyzeBookingRequest("I need a haircut appointment tomorrow evening.", utcToday);

        assertThat(istDecision.preferredDate()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(utcDecision.preferredDate()).isEqualTo(LocalDate.of(2026, 12, 30));
    }
}
