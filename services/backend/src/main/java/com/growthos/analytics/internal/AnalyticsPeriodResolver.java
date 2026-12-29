package com.growthos.analytics.internal;

import com.growthos.tenant.api.BranchLookupService;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/**
 * Resolves bounded date ranges in the business timezone (defaults to Asia/Kolkata).
 * Rejects inverted ranges or ranges exceeding 366 days to keep queries lightweight.
 */
@Component
public class AnalyticsPeriodResolver {

    static final int MAX_RANGE_DAYS = 366;
    static final int DEFAULT_RANGE_DAYS = 30;
    private static final String DEFAULT_TZ = "Asia/Kolkata";

    private final BranchLookupService branchLookup;

    AnalyticsPeriodResolver(BranchLookupService branchLookup) {
        this.branchLookup = branchLookup;
    }

    public record ResolvedPeriod(LocalDate fromDate, LocalDate toDate, Instant fromInstant, Instant toInstant, String timezone) {}

    public ResolvedPeriod resolve(UUID tenantId, LocalDate fromDate, LocalDate toDate, String timezoneOverride) {
        String tz = resolveTimezone(tenantId, timezoneOverride);
        ZoneId zone = ZoneId.of(tz);
        LocalDate today = LocalDate.now(zone);

        LocalDate end = (toDate == null) ? today : toDate;
        LocalDate start = (fromDate == null) ? end.minusDays(DEFAULT_RANGE_DAYS - 1L) : fromDate;

        if (end.isBefore(start)) {
            throw new IllegalArgumentException("toDate must be on or after fromDate.");
        }
        long span = ChronoUnit.DAYS.between(start, end) + 1;
        if (span > MAX_RANGE_DAYS) {
            throw new IllegalArgumentException("Date range cannot exceed " + MAX_RANGE_DAYS + " days.");
        }

        Instant fromInstant = start.atStartOfDay(zone).toInstant();
        Instant toInstant = end.plusDays(1).atStartOfDay(zone).toInstant();
        return new ResolvedPeriod(start, end, fromInstant, toInstant, tz);
    }

    private String resolveTimezone(UUID tenantId, String override) {
        if (override != null && !override.isBlank()) {
            return ZoneId.of(override.trim()).getId();
        }
        List<BranchLookupService.BranchInfo> branches = branchLookup.listBranches(tenantId);
        if (!branches.isEmpty() && branches.get(0).timezone() != null && !branches.get(0).timezone().isBlank()) {
            return ZoneId.of(branches.get(0).timezone()).getId();
        }
        return DEFAULT_TZ;
    }
}
