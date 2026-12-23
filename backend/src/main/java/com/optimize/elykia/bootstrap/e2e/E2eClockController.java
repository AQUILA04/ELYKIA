package com.optimize.elykia.bootstrap.e2e;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;

@RestController
@Profile("e2e-system")
@RequestMapping("/api/e2e-control/clock")
public class E2eClockController {

    private final MutableTestClock clock;

    public E2eClockController(MutableTestClock clock) {
        this.clock = clock;
    }

    @GetMapping
    public ClockStateResponse current() {
        return snapshot();
    }

    @PostMapping("/advance")
    public ClockStateResponse advance(@RequestBody(required = false) AdvanceRequest request) {
        long days = request != null && request.days() != null ? request.days() : 0L;
        long hours = request != null && request.hours() != null ? request.hours() : 0L;
        long minutes = request != null && request.minutes() != null ? request.minutes() : 0L;
        Duration delta = Duration.ofDays(days).plusHours(hours).plusMinutes(minutes);
        clock.advance(delta);
        return snapshot();
    }

    @PostMapping("/set")
    public ClockStateResponse set(@RequestBody SetInstantRequest request) {
        clock.setInstant(Instant.parse(request.instant()));
        return snapshot();
    }

    @PostMapping("/reset")
    public ClockStateResponse reset() {
        clock.reset();
        return snapshot();
    }

    private ClockStateResponse snapshot() {
        Instant now = clock.instant();
        return new ClockStateResponse(
                now.toString(),
                LocalDate.ofInstant(now, clock.getZone()).toString(),
                clock.getZone().getId(),
                clock.isFixed(),
                clock.getOffset().toSeconds());
    }

    public record AdvanceRequest(Long days, Long hours, Long minutes) {
    }

    public record SetInstantRequest(String instant) {
    }

    public record ClockStateResponse(
            String instant,
            String localDate,
            String zoneId,
            boolean fixed,
            long offsetSeconds) {
    }
}
