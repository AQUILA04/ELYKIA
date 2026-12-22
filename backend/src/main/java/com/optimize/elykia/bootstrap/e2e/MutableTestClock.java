package com.optimize.elykia.bootstrap.e2e;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Horloge thread-safe pilotable uniquement sous le profil {@code e2e-system}.
 * Supporte soit un décalage cumulé ({@link #advance(Duration)}), soit un instant figé ({@link #setInstant(Instant)}).
 */
public class MutableTestClock extends Clock {

    private final Clock baseClock;
    private final ZoneId zone;
    private final AtomicReference<Duration> offset = new AtomicReference<>(Duration.ZERO);
    private final AtomicReference<Instant> fixedInstant = new AtomicReference<>(null);

    public MutableTestClock() {
        this(Clock.systemDefaultZone());
    }

    public MutableTestClock(Clock baseClock) {
        this.baseClock = Objects.requireNonNull(baseClock, "baseClock requis");
        this.zone = baseClock.getZone();
    }

    @Override
    public ZoneId getZone() {
        return zone;
    }

    @Override
    public Clock withZone(ZoneId newZone) {
        Objects.requireNonNull(newZone, "newZone requis");
        if (zone.equals(newZone)) {
            return this;
        }
        return new ZoneViewClock(this, newZone);
    }

    @Override
    public Instant instant() {
        Instant fixed = fixedInstant.get();
        if (fixed != null) {
            return fixed;
        }
        return baseClock.instant().plus(offset.get());
    }

    public Instant advance(Duration delta) {
        Objects.requireNonNull(delta, "delta requis");
        if (fixedInstant.get() != null) {
            return fixedInstant.updateAndGet(cur -> (cur != null ? cur : baseClock.instant()).plus(delta));
        }
        Duration next = offset.updateAndGet(cur -> cur.plus(delta));
        return baseClock.instant().plus(next);
    }

    public Instant advanceDays(long days) {
        return advance(Duration.ofDays(days));
    }

    public Instant setInstant(Instant target) {
        Objects.requireNonNull(target, "target requis");
        offset.set(Duration.ZERO);
        fixedInstant.set(target);
        return target;
    }

    public Instant reset() {
        fixedInstant.set(null);
        offset.set(Duration.ZERO);
        return baseClock.instant();
    }

    public boolean isFixed() {
        return fixedInstant.get() != null;
    }

    public Duration getOffset() {
        return offset.get();
    }

    private static final class ZoneViewClock extends Clock {
        private final MutableTestClock delegate;
        private final ZoneId zone;

        private ZoneViewClock(MutableTestClock delegate, ZoneId zone) {
            this.delegate = delegate;
            this.zone = zone;
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId newZone) {
            return delegate.withZone(newZone);
        }

        @Override
        public Instant instant() {
            return delegate.instant();
        }
    }
}
