package com.growthos.shared.web;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Lightweight single-instance fixed-window rate limiter for MVP deployments.
 * Limitation: counters live in JVM memory and reset on restart; horizontal scaling
 * should swap in a Valkey/Redis-backed RateLimiter implementation.
 */
@Component
public class InMemoryRateLimiter implements RateLimiter {

    private static final int MAX_BUCKETS = 10_000;

    private final Map<String, WindowBucket> buckets = new ConcurrentHashMap<>();

    @Override
    public RateLimitDecision check(String key, int maxRequests, long windowSeconds) {
        long nowEpoch = Instant.now().getEpochSecond();
        if (buckets.size() > MAX_BUCKETS) {
            buckets.entrySet().removeIf(e -> e.getValue().expiresAtEpoch <= nowEpoch);
        }

        WindowBucket bucket = buckets.compute(key, (k, existing) -> {
            if (existing == null || existing.expiresAtEpoch <= nowEpoch) {
                return new WindowBucket(nowEpoch + windowSeconds);
            }
            return existing;
        });

        int count = bucket.count.incrementAndGet();
        long retryAfter = Math.max(1L, bucket.expiresAtEpoch - nowEpoch);
        if (count > maxRequests) {
            return new RateLimitDecision(false, 0L, retryAfter);
        }
        return new RateLimitDecision(true, Math.max(0L, maxRequests - count), 0L);
    }

    private static final class WindowBucket {
        final long expiresAtEpoch;
        final AtomicInteger count = new AtomicInteger(0);

        WindowBucket(long expiresAtEpoch) {
            this.expiresAtEpoch = expiresAtEpoch;
        }
    }
}
