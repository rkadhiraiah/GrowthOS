package com.growthos.shared.web;

/**
 * Rate limiter abstraction so the single-instance in-memory MVP implementation
 * can be replaced with a distributed Valkey/Redis limiter without touching filters.
 */
public interface RateLimiter {

    RateLimitDecision check(String key, int maxRequests, long windowSeconds);

    record RateLimitDecision(boolean allowed, long remaining, long retryAfterSeconds) {}
}
