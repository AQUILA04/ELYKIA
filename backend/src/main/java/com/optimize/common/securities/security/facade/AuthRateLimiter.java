package com.optimize.common.securities.security.facade;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.optimize.common.securities.exception.RateLimitExceededException;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Limiteur anti-brute-force en mémoire (Caffeine) protégeant les endpoints d'authentification
 * (/api/auth/signin, /api/auth/refreshtoken, /oauth2/login).
 */
@Component
public class AuthRateLimiter {

    private final SecurityAuthProperties properties;
    private final Cache<String, AtomicInteger> attemptCounters;

    public AuthRateLimiter(SecurityAuthProperties properties) {
        this.properties = properties;
        long windowSeconds = Math.max(10L, properties.getRateLimit().getWindowSeconds());
        this.attemptCounters = Caffeine.newBuilder()
                .expireAfterWrite(Duration.ofSeconds(windowSeconds))
                .maximumSize(50_000)
                .build();
    }

    public void checkAllowed(String scope, String clientIp, String principal) {
        if (!properties.getRateLimit().isEnabled()) {
            return;
        }
        String key = buildKey(scope, clientIp, principal);
        AtomicInteger counter = attemptCounters.getIfPresent(key);
        if (counter != null && counter.get() >= properties.getRateLimit().getMaxAttempts()) {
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
        AtomicInteger counter = attemptCounters.get(key, k -> new AtomicInteger(0));
        if (counter != null) {
            counter.incrementAndGet();
        }
    }

    public void recordSuccess(String scope, String clientIp, String principal) {
        if (!properties.getRateLimit().isEnabled()) {
            return;
        }
        attemptCounters.invalidate(buildKey(scope, clientIp, principal));
    }

    private String buildKey(String scope, String clientIp, String principal) {
        String ip = StringUtils.hasText(clientIp) ? clientIp.trim() : "unknown";
        String user = StringUtils.hasText(principal) ? principal.trim().toLowerCase(Locale.ROOT) : "anonymous";
        return scope + "|" + ip + "|" + user;
    }
}
