package com.optimize.elykia.ai.application;

import com.optimize.elykia.ai.domain.AiRateLimitExceededException;
import com.optimize.elykia.ai.infrastructure.config.AiProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Limiteur de débit par utilisateur (minute / jour / semaine).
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
    private final ConcurrentHashMap<Long, UserWindow> windowsByUser = new ConcurrentHashMap<>();

    public void check(Long userId) {
        int minuteLimit = aiProperties.getRateLimitPerUserPerMinute();
        int dailyLimit = aiProperties.getRateLimitPerUserPerDay();
        int weeklyLimit = aiProperties.getRateLimitPerUserPerWeek();
        long now = clock.millis();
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
                throw new AiRateLimitExceededException(
                        "Trop de requêtes IA (" + minuteLimit + "/minute). Réessayez dans un instant.");
            }

            long countDay = timestamps.stream().filter(t -> t >= dayStart).count();
            if (countDay >= dailyLimit) {
                throw new AiRateLimitExceededException(
                        "Quota IA atteint (" + dailyLimit + "/jour). Réessayez demain.");
            }

            if (timestamps.size() >= weeklyLimit) {
                throw new AiRateLimitExceededException(
                        "Quota IA atteint (" + weeklyLimit + "/semaine). Réessayez la semaine prochaine.");
            }

            timestamps.addLast(now);
        } finally {
            window.lock.unlock();
        }
    }

    private static final class UserWindow {
        final ReentrantLock lock = new ReentrantLock();
        final Deque<Long> timestamps = new ArrayDeque<>();
    }
}
