package com.growthos.booking.internal;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SlotGeneratorEdgeCaseTest {

    @Test
    void ec018SpringForwardNonExistentLocalTimeProducesUniqueExactDurationUtcSlots() {
        ZoneId ny = ZoneId.of("America/New_York");
        LocalDate springForward = LocalDate.of(2026, 3, 8); // 02:00 jumps to 03:00
        UUID resourceId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        ResourceAvailabilityEntity window = new ResourceAvailabilityEntity(
                UUID.randomUUID(), UUID.randomUUID(), resourceId,
                (short) springForward.getDayOfWeek().getValue(),
                LocalTime.of(1, 0), LocalTime.of(5, 0), 30, Instant.now()
        );

        List<BookingDtos.AvailableSlot> slots = SlotGenerator.generateForDay(
                resourceId, "Stylist", branchId, ny, springForward,
                30, 0, 50000L, "USD",
                LocalTime.of(1, 0), LocalTime.of(5, 0),
                List.of(window), List.of(), null
        );

        Set<Instant> uniqueStarts = new HashSet<>();
        for (BookingDtos.AvailableSlot s : slots) {
            assertThat(uniqueStarts.add(s.startAt())).isTrue();
            assertThat(Duration.between(s.startAt(), s.endAt())).isEqualTo(Duration.ofMinutes(30));
            ZonedDateTime localStart = s.startAt().atZone(ny);
            // Local hour 02:xx does not exist on DST spring-forward date.
            assertThat(localStart.getHour()).isNotEqualTo(2);
        }
        assertThat(slots).isNotEmpty();
    }

    @Test
    void ec018FallBackAmbiguousLocalTimeProducesMonotonicNonOverlappingSlots() {
        ZoneId ny = ZoneId.of("America/New_York");
        LocalDate fallBack = LocalDate.of(2026, 11, 1); // 02:00 falls back to 01:00
        UUID resourceId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        ResourceAvailabilityEntity window = new ResourceAvailabilityEntity(
                UUID.randomUUID(), UUID.randomUUID(), resourceId,
                (short) fallBack.getDayOfWeek().getValue(),
                LocalTime.of(0, 30), LocalTime.of(3, 30), 30, Instant.now()
        );

        List<BookingDtos.AvailableSlot> slots = SlotGenerator.generateForDay(
                resourceId, "Stylist", branchId, ny, fallBack,
                30, 0, 50000L, "USD",
                LocalTime.of(0, 30), LocalTime.of(3, 30),
                List.of(window), List.of(), null
        );

        Set<Instant> uniqueStarts = new HashSet<>();
        Instant prevEnd = null;
        for (BookingDtos.AvailableSlot s : slots) {
            assertThat(uniqueStarts.add(s.startAt())).isTrue();
            assertThat(Duration.between(s.startAt(), s.endAt())).isEqualTo(Duration.ofMinutes(30));
            if (prevEnd != null) {
                assertThat(s.startAt()).isAfterOrEqualTo(prevEnd);
            }
            prevEnd = s.endAt();
        }
        assertThat(slots).isNotEmpty();
    }
}
