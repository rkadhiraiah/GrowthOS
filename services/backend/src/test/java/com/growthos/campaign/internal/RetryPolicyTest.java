package com.growthos.campaign.internal;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class RetryPolicyTest {

    private final RetryPolicy policy = new RetryPolicy();

    @Test
    void retriesOnlyWhenRetryableAndBelowMaxAttempts() {
        assertThat(policy.shouldRetry(1, 3, true)).isTrue();
        assertThat(policy.shouldRetry(2, 3, true)).isTrue();
        assertThat(policy.shouldRetry(3, 3, true)).isFalse();
        assertThat(policy.shouldRetry(1, 3, false)).isFalse();
    }

    @Test
    void appliesBoundedExponentialBackoff() {
        Instant now = Instant.parse("2026-12-29T10:00:00Z");
        assertThat(Duration.between(now, policy.nextRunAt(now, 1))).isEqualTo(Duration.ofSeconds(5));
        assertThat(Duration.between(now, policy.nextRunAt(now, 2))).isEqualTo(Duration.ofSeconds(10));
        assertThat(Duration.between(now, policy.nextRunAt(now, 3))).isEqualTo(Duration.ofSeconds(20));
        assertThat(Duration.between(now, policy.nextRunAt(now, 10))).isEqualTo(Duration.ofSeconds(300));
    }
}
