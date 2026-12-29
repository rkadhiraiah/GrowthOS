package com.growthos.ads.internal;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AdAnalyticsServiceTest {

    @Test
    void calculatesCtrCpcAndRoasSafelyWithoutDivisionByZero() {
        assertThat(AdAnalyticsService.ctr(600, 20000)).isEqualTo(3.0);
        assertThat(AdAnalyticsService.ctr(10, 0)).isNull();
        assertThat(AdAnalyticsService.cpc(300000, 600)).isEqualTo(500L);
        assertThat(AdAnalyticsService.cpc(300000, 0)).isNull();
        assertThat(AdAnalyticsService.ratioFloor(300000, 0)).isNull();
        assertThat(AdAnalyticsService.roas(600000, 300000)).isEqualTo(2.0);
        assertThat(AdAnalyticsService.roas(600000, 0)).isNull();
    }
}
