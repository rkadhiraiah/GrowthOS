package com.growthos.booking.internal;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SlotGeneratorTest {

    @Test
    void generatesSlotsRespectingBufferTimeOffAndBookings() {
        UUID resourceId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        ZoneId ist = ZoneId.of("Asia/Kolkata");
        LocalDate date = LocalDate.of(2026, 12, 29);

        ResourceAvailabilityEntity win = new ResourceAvailabilityEntity(
                UUID.randomUUID(), UUID.randomUUID(), resourceId, (short) date.getDayOfWeek().getValue(),
                LocalTime.of(10, 0), LocalTime.of(12, 0), 30, Instant.now()
        );

        Instant bookedStart = SlotGenerator.toSafeUtc(date, LocalTime.of(10, 30), ist);
        Instant bookedEnd = SlotGenerator.toSafeUtc(date, LocalTime.of(11, 0), ist);
        Instant timeOffStart = SlotGenerator.toSafeUtc(date, LocalTime.of(11, 30), ist);
        Instant timeOffEnd = SlotGenerator.toSafeUtc(date, LocalTime.of(12, 0), ist);

        List<BookingDtos.AvailableSlot> slots = SlotGenerator.generateForDay(
                resourceId, "Dr. Mehta", branchId, ist, date,
                30, 0, 50000, "INR",
                LocalTime.of(9, 0), LocalTime.of(18, 0),
                List.of(win),
                List.of(
                        new SlotGenerator.TimeWindow(bookedStart, bookedEnd),
                        new SlotGenerator.TimeWindow(timeOffStart, timeOffEnd)
                ),
                null
        );

        assertThat(slots).extracting(BookingDtos.AvailableSlot::localStartTime)
                .containsExactly("10:00", "11:00");
    }

    @Test
    void handlesDstSpringForwardAndFallBackWithoutDuplicateUtcInstants() {
        UUID resourceId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        ZoneId ny = ZoneId.of("America/New_York");

        // Spring forward in US/Eastern: 2026-03-08 clocks jump 02:00 -> 03:00
        LocalDate springDay = LocalDate.of(2026, 3, 8);
        ResourceAvailabilityEntity springWin = new ResourceAvailabilityEntity(
                UUID.randomUUID(), UUID.randomUUID(), resourceId, (short) springDay.getDayOfWeek().getValue(),
                LocalTime.of(1, 0), LocalTime.of(4, 0), 60, Instant.now()
        );
        List<BookingDtos.AvailableSlot> springSlots = SlotGenerator.generateForDay(
                resourceId, "Agent NY", branchId, ny, springDay,
                60, 0, 10000, "USD",
                LocalTime.of(0, 0), LocalTime.of(23, 59),
                List.of(springWin), List.of(), null
        );
        // Only 2 actual elapsed hours exist between 01:00 EST and 04:00 EDT.
        assertThat(springSlots).hasSize(2);
        assertThat(springSlots.stream().map(BookingDtos.AvailableSlot::startAt).distinct().count()).isEqualTo(2);

        // Fall back in US/Eastern: 2026-11-01 clocks repeat 01:00-02:00
        LocalDate fallDay = LocalDate.of(2026, 11, 1);
        ResourceAvailabilityEntity fallWin = new ResourceAvailabilityEntity(
                UUID.randomUUID(), UUID.randomUUID(), resourceId, (short) fallDay.getDayOfWeek().getValue(),
                LocalTime.of(0, 0), LocalTime.of(3, 0), 60, Instant.now()
        );
        List<BookingDtos.AvailableSlot> fallSlots = SlotGenerator.generateForDay(
                resourceId, "Agent NY", branchId, ny, fallDay,
                60, 0, 10000, "USD",
                LocalTime.of(0, 0), LocalTime.of(23, 59),
                List.of(fallWin), List.of(), null
        );
        // Strict UTC stepping ensures zero duplicate UTC instants during ambiguous local hour.
        assertThat(fallSlots.stream().map(BookingDtos.AvailableSlot::startAt).distinct().count())
                .isEqualTo(fallSlots.size());
        assertThat(fallSlots).hasSize(4);
    }
}
