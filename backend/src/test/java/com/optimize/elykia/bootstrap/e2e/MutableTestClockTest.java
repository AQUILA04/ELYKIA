package com.optimize.elykia.bootstrap.e2e;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MutableTestClockTest {

    @Test
    void supportsAdvanceSetAndReset() {
        Instant base = Instant.parse("2026-12-21T10:00:00Z");
        MutableTestClock clock = new MutableTestClock(Clock.fixed(base, ZoneId.of("UTC")));

        assertEquals(base, clock.instant());
        assertFalse(clock.isFixed());

        clock.advance(Duration.ofDays(3).plusHours(2));
        assertEquals(Instant.parse("2026-12-24T12:00:00Z"), clock.instant());
        assertEquals(Duration.ofDays(3).plusHours(2), clock.getOffset());

        Instant pinned = Instant.parse("2027-01-15T08:00:00Z");
        clock.setInstant(pinned);
        assertTrue(clock.isFixed());
        assertEquals(pinned, clock.instant());

        clock.advanceDays(5);
        assertEquals(Instant.parse("2027-01-20T08:00:00Z"), clock.instant());

        clock.reset();
        assertFalse(clock.isFixed());
        assertEquals(Duration.ZERO, clock.getOffset());
        assertEquals(base, clock.instant());
    }

    @Test
    void withZoneDelegatesInstant() {
        Instant base = Instant.parse("2026-12-21T10:00:00Z");
        MutableTestClock clock = new MutableTestClock(Clock.fixed(base, ZoneId.of("UTC")));
        Clock view = clock.withZone(ZoneId.of("Africa/Lome"));

        clock.advanceDays(1);
        assertEquals(Instant.parse("2026-12-22T10:00:00Z"), view.instant());
        assertEquals(ZoneId.of("Africa/Lome"), view.getZone());
    }
}
