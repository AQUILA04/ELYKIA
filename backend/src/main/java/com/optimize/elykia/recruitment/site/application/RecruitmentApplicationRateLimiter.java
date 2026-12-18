package com.optimize.elykia.recruitment.site.application;

import com.optimize.common.entities.exception.ApplicationException;
import com.optimize.common.securities.redis.SharedRateLimitStore;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.concurrent.ConcurrentHashMap;

@Component
@RequiredArgsConstructor
public class RecruitmentApplicationRateLimiter {

    private final com.optimize.elykia.recruitment.site.config.RecruitmentSiteProperties siteProperties;
    private final SharedRateLimitStore sharedCounters;
    private final Map<String, List<Instant>> attemptsByIp = new ConcurrentHashMap<>();

    public void check(String clientIp) {
        int limit = siteProperties.getMaxApplicationsPerIpPerHour();
        OptionalInt shared = sharedCounters.tryAcquire("ratelimit:recruitment:" + clientIp,
                System.currentTimeMillis(),
                List.of(new SharedRateLimitStore.Window(Duration.ofHours(1), limit)));
        if (shared.isPresent()) {
            if (shared.getAsInt() >= 0) {
                throw tooMany();
            }
            return;
        }
        Instant oneHourAgo = Instant.now().minusSeconds(3600);
        List<Instant> attempts = attemptsByIp.computeIfAbsent(clientIp, k -> new ArrayList<>());
        synchronized (attempts) {
            attempts.removeIf(t -> t.isBefore(oneHourAgo));
            if (attempts.size() >= limit) {
                throw tooMany();
            }
            attempts.add(Instant.now());
        }
    }

    private static ApplicationException tooMany() {
        return new ApplicationException("Trop de candidatures envoyées. Réessayez plus tard.");
    }
}
