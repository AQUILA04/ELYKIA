package com.optimize.common.securities.security.facade;

import com.optimize.common.securities.exception.RateLimitExceededException;
import com.optimize.common.securities.redis.TestRateLimitStores;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuthRateLimiterTest {

    @Test
    void blocksAfterMaxAttemptsAndResetsOnSuccess() {
        SecurityAuthProperties props = new SecurityAuthProperties();
        props.getRateLimit().setEnabled(true);
        props.getRateLimit().setMaxAttempts(3);
        props.getRateLimit().setWindowSeconds(60);

        AuthRateLimiter limiter = new AuthRateLimiter(props, TestRateLimitStores.local());

        limiter.recordFailure("signin", "10.0.0.1", "admin");
        limiter.recordFailure("signin", "10.0.0.1", "admin");
        assertThatCode(() -> limiter.checkAllowed("signin", "10.0.0.1", "admin")).doesNotThrowAnyException();

        limiter.recordFailure("signin", "10.0.0.1", "admin");
        assertThatThrownBy(() -> limiter.checkAllowed("signin", "10.0.0.1", "admin"))
                .isInstanceOf(RateLimitExceededException.class);

        // Un autre utilisateur ou IP n'est pas bloqué
        assertThatCode(() -> limiter.checkAllowed("signin", "10.0.0.2", "admin")).doesNotThrowAnyException();

        // Après succès, le compteur est remis à zéro
        limiter.recordSuccess("signin", "10.0.0.1", "admin");
        assertThatCode(() -> limiter.checkAllowed("signin", "10.0.0.1", "admin")).doesNotThrowAnyException();
    }
}
