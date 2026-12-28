package com.growthos.booking.internal;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Pure, deterministic, timezone- and DST-aware appointment slot generator.
 * Uses java.time ZonedDateTime rules so spring-forward gaps never produce non-existent
 * local times and fall-back transitions never duplicate ambiguous UTC instants.
 */
final class SlotGenerator {

    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    private SlotGenerator() {}

    record TimeWindow(Instant start, Instant end) {
        boolean overlaps(Instant otherStart, Instant otherEnd) {
            return start.isBefore(otherEnd) && end.isAfter(otherStart);
        }
    }

    static List<BookingDtos.AvailableSlot> generateForDay(
            UUID resourceId,
            String resourceName,
            UUID branchId,
            ZoneId branchZone,
            LocalDate localDate,
            int serviceDurationMinutes,
            int bufferMinutes,
            long priceMinorUnits,
            String currency,
            LocalTime branchOpen,
            LocalTime branchClose,
            List<ResourceAvailabilityEntity> windows,
            List<TimeWindow> blockedRanges,
            Instant earliestAllowed
    ) {
        if (serviceDurationMinutes <= 0 || branchOpen == null || branchClose == null || !branchClose.isAfter(branchOpen)) {
            return List.of();
        }

        Duration serviceDuration = Duration.ofMinutes(serviceDurationMinutes);
        Duration totalStepBlock = Duration.ofMinutes((long) serviceDurationMinutes + Math.max(0, bufferMinutes));
        List<BookingDtos.AvailableSlot> result = new ArrayList<>();

        Instant dayOpenUtc = toSafeUtc(localDate, branchOpen, branchZone);
        Instant dayCloseUtc = toSafeUtc(localDate, branchClose, branchZone);
        if (!dayCloseUtc.isAfter(dayOpenUtc)) {
            return List.of();
        }

        for (ResourceAvailabilityEntity win : windows) {
            if (!win.isActive()) continue;
            LocalTime effectiveStart = win.getStartTime().isAfter(branchOpen) ? win.getStartTime() : branchOpen;
            LocalTime effectiveEnd = win.getEndTime().isBefore(branchClose) ? win.getEndTime() : branchClose;
            if (!effectiveEnd.isAfter(effectiveStart)) continue;

            Instant winStartUtc = toSafeUtc(localDate, effectiveStart, branchZone);
            Instant winEndUtc = toSafeUtc(localDate, effectiveEnd, branchZone);
            if (winStartUtc.isBefore(dayOpenUtc)) winStartUtc = dayOpenUtc;
            if (winEndUtc.isAfter(dayCloseUtc)) winEndUtc = dayCloseUtc;

            Duration step = Duration.ofMinutes(Math.max(5, win.getSlotIntervalMinutes()));
            Instant cursor = winStartUtc;

            while (!cursor.plus(serviceDuration).isAfter(winEndUtc)) {
                Instant slotEnd = cursor.plus(serviceDuration);
                Instant blockEnd = cursor.plus(totalStepBlock);

                boolean inPast = earliestAllowed != null && cursor.isBefore(earliestAllowed);
                boolean blocked = false;
                if (!inPast) {
                    for (TimeWindow busy : blockedRanges) {
                        if (busy.overlaps(cursor, blockEnd)) {
                            blocked = true;
                            break;
                        }
                    }
                }

                if (!inPast && !blocked) {
                    ZonedDateTime localStart = cursor.atZone(branchZone);
                    ZonedDateTime localEnd = slotEnd.atZone(branchZone);
                    result.add(new BookingDtos.AvailableSlot(
                            resourceId,
                            resourceName,
                            branchId,
                            branchZone.getId(),
                            localDate,
                            cursor,
                            slotEnd,
                            localStart.toLocalTime().format(HH_MM),
                            localEnd.toLocalTime().format(HH_MM),
                            priceMinorUnits,
                            currency
                    ));
                }

                cursor = cursor.plus(step);
            }
        }

        result.sort(Comparator.comparing(BookingDtos.AvailableSlot::startAt));
        return result;
    }

    /**
     * Converts a branch local date/time to a deterministic UTC Instant.
     * During DST spring-forward gaps, Java advances the local time to the first valid instant after the gap;
     * during DST fall-back overlaps, withEarlierOffsetAtOverlap picks the first occurrence deterministically.
     */
    static Instant toSafeUtc(LocalDate date, LocalTime time, ZoneId zone) {
        return ZonedDateTime.of(date, time, zone).withEarlierOffsetAtOverlap().toInstant();
    }
}
