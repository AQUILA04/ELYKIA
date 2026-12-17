package com.optimize.elykia.ai.application;

import com.optimize.common.securities.redis.TestRateLimitStores;
import com.optimize.elykia.ai.domain.AiRateLimitExceededException;
import com.optimize.elykia.ai.infrastructure.config.AiProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiRateLimiterTest {

    @Mock
    private AiProperties aiProperties;

    private AiRateLimiter rateLimiter;

    @BeforeEach
    void setUp() {
        when(aiProperties.getRateLimitPerUserPerMinute()).thenReturn(2);
        when(aiProperties.getRateLimitPerUserPerDay()).thenReturn(10);
        when(aiProperties.getRateLimitPerUserPerWeek()).thenReturn(20);
        Clock fixed = Clock.fixed(Instant.parse("2026-12-17T10:00:00Z"), ZoneOffset.UTC);
        rateLimiter = new AiRateLimiter(aiProperties, fixed, TestRateLimitStores.local());
    }

    @Test
    void allowsRequestsUnderAllLimits() {
        assertDoesNotThrow(() -> {
            rateLimiter.check(42L);
            rateLimiter.check(42L);
        });
    }

    @Test
    void rejectsWhenMinuteLimitExceeded() {
        rateLimiter.check(7L);
        rateLimiter.check(7L);
        assertThrows(AiRateLimitExceededException.class, () -> rateLimiter.check(7L));
    }

    @Test
    void rejectsWhenDailyLimitExceeded() {
        when(aiProperties.getRateLimitPerUserPerMinute()).thenReturn(10);
        for (int i = 0; i < 10; i++) {
            rateLimiter.check(8L);
        }
        assertThrows(AiRateLimitExceededException.class, () -> rateLimiter.check(8L));
    }

    @Test
    void rejectsWhenWeeklyLimitExceededEvenIfDailyOk() {
        when(aiProperties.getRateLimitPerUserPerMinute()).thenReturn(50);
        when(aiProperties.getRateLimitPerUserPerDay()).thenReturn(50);
        when(aiProperties.getRateLimitPerUserPerWeek()).thenReturn(5);
        for (int i = 0; i < 5; i++) {
            rateLimiter.check(9L);
        }
        assertThrows(AiRateLimitExceededException.class, () -> rateLimiter.check(9L));
    }

    @Test
    void isolatesLimitsPerUser() {
        rateLimiter.check(1L);
        rateLimiter.check(1L);
        assertDoesNotThrow(() -> rateLimiter.check(2L));
    }
}
