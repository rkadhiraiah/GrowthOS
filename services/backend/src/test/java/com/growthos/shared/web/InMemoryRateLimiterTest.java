package com.growthos.shared.web;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class InMemoryRateLimiterTest {

    @Test
    void enforcesWindowLimitAndIsolatesKeys() {
        InMemoryRateLimiter limiter = new InMemoryRateLimiter();
        assertThat(limiter.check("auth:1.2.3.4", 2, 60).allowed()).isTrue();
        assertThat(limiter.check("auth:1.2.3.4", 2, 60).allowed()).isTrue();
        RateLimiter.RateLimitDecision blocked = limiter.check("auth:1.2.3.4", 2, 60);
        assertThat(blocked.allowed()).isFalse();
        assertThat(blocked.retryAfterSeconds()).isGreaterThanOrEqualTo(1L);

        // Separate client IP remains unaffected
        assertThat(limiter.check("auth:5.6.7.8", 2, 60).allowed()).isTrue();
    }
}
