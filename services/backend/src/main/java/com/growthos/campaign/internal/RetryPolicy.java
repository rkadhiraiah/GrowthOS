package com.growthos.campaign.internal;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * Bounded exponential backoff retry policy (NFR-004).
 * Never retries ambiguous provider outcomes blindly.
 */
@Component
public class RetryPolicy {

    private static final long BASE_DELAY_SECONDS = 5L;
    private static final long MAX_DELAY_SECONDS = 300L;

    public boolean shouldRetry(int attemptCount, int maxAttempts, boolean retryable) {
        return retryable && attemptCount < maxAttempts;
    }

    public Instant nextRunAt(Instant now, int attemptCount) {
        long exponent = Math.max(0, attemptCount - 1);
        long delaySeconds = Math.min(MAX_DELAY_SECONDS, BASE_DELAY_SECONDS * (1L << Math.min(exponent, 6)));
        return now.plus(Duration.ofSeconds(delaySeconds));
    }
}
