package com.optimize.common.securities.security.facade;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.optimize.common.securities.exception.RateLimitExceededException;
import com.optimize.common.securities.redis.SharedRateLimitStore;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Limiteur anti-brute-force protégeant les endpoints d'authentification
 * (/api/auth/signin, /api/auth/refreshtoken, /oauth2/login). Compteurs dans Redis,
 * en mémoire locale quand Redis est absent.
 */
@Component
public class AuthRateLimiter {

    private final SecurityAuthProperties properties;
    private final SharedRateLimitStore sharedCounters;
    private final Cache<String, AtomicInteger> attemptCounters;

    public AuthRateLimiter(SecurityAuthProperties properties, SharedRateLimitStore sharedCounters) {
        this.properties = properties;
        this.sharedCounters = sharedCounters;
        this.attemptCounters = Caffeine.newBuilder()
                .expireAfterWrite(windowLength())
                .maximumSize(50_000)
                .build();
    }

    public void checkAllowed(String scope, String clientIp, String principal) {
        if (!properties.getRateLimit().isEnabled()) {
            return;
        }
        String key = buildKey(scope, clientIp, principal);
        Optional<Long> shared = sharedCounters.count(key);
        AtomicInteger local = attemptCounters.getIfPresent(key);
        long attempts = Math.max(shared.orElse(0L), local == null ? 0 : local.get());
        if (attempts >= properties.getRateLimit().getMaxAttempts()) {
            throw new RateLimitExceededException(
                    "Trop de tentatives d'authentification. Veuillez réessayer ultérieurement.",
                    properties.getRateLimit().getWindowSeconds());
        }
    }

    public void recordFailure(String scope, String clientIp, String principal) {
        if (!properties.getRateLimit().isEnabled()) {
            return;
        }
        String key = buildKey(scope, clientIp, principal);
        if (sharedCounters.increment(key, windowLength())) {
            return;
        }
        AtomicInteger counter = attemptCounters.get(key, k -> new AtomicInteger(0));
        if (counter != null) {
            counter.incrementAndGet();
        }
    }

    public void recordSuccess(String scope, String clientIp, String principal) {
        if (!properties.getRateLimit().isEnabled()) {
            return;
        }
        String key = buildKey(scope, clientIp, principal);
        attemptCounters.invalidate(key);
        sharedCounters.delete(key);
    }

    private Duration windowLength() {
        return Duration.ofSeconds(Math.max(10L, properties.getRateLimit().getWindowSeconds()));
    }

    private String buildKey(String scope, String clientIp, String principal) {
        String ip = StringUtils.hasText(clientIp) ? clientIp.trim() : "unknown";
        String user = StringUtils.hasText(principal) ? principal.trim().toLowerCase(Locale.ROOT) : "anonymous";
        return "ratelimit:auth:" + scope + "|" + ip + "|" + user;
    }
}
