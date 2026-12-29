package com.growthos.shared.web;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Lightweight request-rate protection for auth and API routes.
 * Auth endpoints (login/register) have a stricter limit to blunt brute-force attempts.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class ApiRateLimitFilter extends OncePerRequestFilter {

    private final RateLimiter rateLimiter;
    private final TrustedClientIpResolver clientIpResolver;
    private final boolean enabled;
    private final int authPerMinute;
    private final int apiPerMinute;
    private final Counter rateLimitedCounter;

    public ApiRateLimitFilter(
            RateLimiter rateLimiter,
            ObjectProvider<MeterRegistry> meterRegistryProvider,
            @Value("${growthos.rate-limit.enabled:true}") boolean enabled,
            @Value("${growthos.rate-limit.auth-per-minute:30}") int authPerMinute,
            @Value("${growthos.rate-limit.api-per-minute:600}") int apiPerMinute,
            @Value("${growthos.rate-limit.trusted-proxies:}") String trustedProxies
    ) {
        this.rateLimiter = rateLimiter;
        this.clientIpResolver = new TrustedClientIpResolver(trustedProxies);
        this.enabled = enabled;
        this.authPerMinute = authPerMinute;
        this.apiPerMinute = apiPerMinute;
        MeterRegistry registry = meterRegistryProvider.getIfAvailable();
        this.rateLimitedCounter = registry == null ? null : Counter.builder("growthos.security.rate_limited")
                .description("Requests rejected by API rate limiter")
                .register(registry);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!enabled) return true;
        String path = request.getRequestURI();
        return !path.startsWith("/api/") || path.equals("/api/v1/health");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String path = request.getRequestURI();
        String clientIp = resolveClientIp(request);
        boolean isAuth = path.equals("/api/v1/auth/login") || path.equals("/api/v1/auth/register");

        String key = (isAuth ? "auth:" : "api:") + clientIp;
        int limit = isAuth ? authPerMinute : apiPerMinute;
        RateLimiter.RateLimitDecision decision = rateLimiter.check(key, limit, 60L);

        if (!decision.allowed()) {
            if (rateLimitedCounter != null) {
                rateLimitedCounter.increment();
            }
            response.setStatus(429);
            response.setHeader("Retry-After", String.valueOf(decision.retryAfterSeconds()));
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.getWriter().write("{\"type\":\"https://growthos.local/problems/429\",\"title\":\"Too Many Requests\",\"status\":429,\"detail\":\"Rate limit exceeded. Please retry later.\"}");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private String resolveClientIp(HttpServletRequest request) {
        return clientIpResolver.resolve(request);
    }
}
