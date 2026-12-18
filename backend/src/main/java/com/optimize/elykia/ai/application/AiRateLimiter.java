package com.optimize.elykia.ai.application;

import com.optimize.common.securities.redis.SharedRateLimitStore;
import com.optimize.elykia.ai.domain.AiRateLimitExceededException;
import com.optimize.elykia.ai.infrastructure.config.AiProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.OptionalInt;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Limiteur de débit par utilisateur (minute / jour / semaine).
 * Compteurs dans Redis, en mémoire locale quand Redis est absent.
 * Utilise {@link Clock} injectée et {@link ReentrantLock} (évite le pinning des Virtual Threads).
 */
@Component
@RequiredArgsConstructor
public class AiRateLimiter {

    private static final long ONE_MINUTE_MS = Duration.ofMinutes(1).toMillis();
    private static final long ONE_DAY_MS = Duration.ofDays(1).toMillis();
    private static final long ONE_WEEK_MS = Duration.ofDays(7).toMillis();

    private final AiProperties aiProperties;
    private final Clock clock;
    private final SharedRateLimitStore sharedCounters;
    private final ConcurrentHashMap<Long, UserWindow> windowsByUser = new ConcurrentHashMap<>();

    public void check(Long userId) {
        int minuteLimit = aiProperties.getRateLimitPerUserPerMinute();
        int dailyLimit = aiProperties.getRateLimitPerUserPerDay();
        int weeklyLimit = aiProperties.getRateLimitPerUserPerWeek();
        long now = clock.millis();
        OptionalInt shared = sharedCounters.tryAcquire("ratelimit:ai:" + userId, now, List.of(
                new SharedRateLimitStore.Window(Duration.ofMinutes(1), minuteLimit),
                new SharedRateLimitStore.Window(Duration.ofDays(1), dailyLimit),
                new SharedRateLimitStore.Window(Duration.ofDays(7), weeklyLimit)));
        if (shared.isPresent()) {
            switch (shared.getAsInt()) {
                case 0 -> throw minuteExceeded(minuteLimit);
                case 1 -> throw dailyExceeded(dailyLimit);
                case 2 -> throw weeklyExceeded(weeklyLimit);
                default -> {
                    return;
                }
            }
        }
        long minuteStart = now - ONE_MINUTE_MS;
        long dayStart = now - ONE_DAY_MS;
        long weekStart = now - ONE_WEEK_MS;

        UserWindow window = windowsByUser.computeIfAbsent(userId, id -> new UserWindow());
        window.lock.lock();
        try {
            Deque<Long> timestamps = window.timestamps;
            while (!timestamps.isEmpty() && timestamps.peekFirst() < weekStart) {
                timestamps.pollFirst();
            }

            long countMinute = timestamps.stream().filter(t -> t >= minuteStart).count();
            if (countMinute >= minuteLimit) {
                throw minuteExceeded(minuteLimit);
            }

            long countDay = timestamps.stream().filter(t -> t >= dayStart).count();
            if (countDay >= dailyLimit) {
                throw dailyExceeded(dailyLimit);
            }

            if (timestamps.size() >= weeklyLimit) {
                throw weeklyExceeded(weeklyLimit);
            }

            timestamps.addLast(now);
        } finally {
            window.lock.unlock();
        }
    }

    private static AiRateLimitExceededException minuteExceeded(int limit) {
        return new AiRateLimitExceededException(
                "Trop de requêtes IA (" + limit + "/minute). Réessayez dans un instant.");
    }

    private static AiRateLimitExceededException dailyExceeded(int limit) {
        return new AiRateLimitExceededException(
                "Quota IA atteint (" + limit + "/jour). Réessayez demain.");
    }

    private static AiRateLimitExceededException weeklyExceeded(int limit) {
        return new AiRateLimitExceededException(
                "Quota IA atteint (" + limit + "/semaine). Réessayez la semaine prochaine.");
    }

    private static final class UserWindow {
        final ReentrantLock lock = new ReentrantLock();
        final Deque<Long> timestamps = new ArrayDeque<>();
    }
}
