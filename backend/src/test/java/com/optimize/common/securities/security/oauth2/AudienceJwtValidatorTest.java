package com.optimize.common.securities.security.oauth2;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AudienceJwtValidatorTest {

    @Test
    void acceptsMatchingAudience() {
        var validator = new AudienceJwtValidator(List.of("elykia-api"), true, false);
        Jwt jwt = jwtWithClaims(Map.of("aud", List.of("elykia-api")));
        assertThat(validator.validate(jwt).hasErrors()).isFalse();
    }

    @Test
    void acceptsAzpFallbackWhenEnabled() {
        var validator = new AudienceJwtValidator(List.of("elykia-web"), true, true);
        Jwt jwt = jwtWithClaims(Map.of("aud", List.of("account"), "azp", "elykia-web"));
        assertThat(validator.validate(jwt).hasErrors()).isFalse();
    }

    @Test
    void rejectsUnknownAudienceAndAzp() {
        var validator = new AudienceJwtValidator(List.of("elykia-api"), true, true);
        Jwt jwt = jwtWithClaims(Map.of("aud", List.of("other-api"), "azp", "other-client"));
        assertThat(validator.validate(jwt).hasErrors()).isTrue();
    }

    @Test
    void bypassesWhenEnforceAudienceIsFalse() {
        var validator = new AudienceJwtValidator(List.of("elykia-api"), false, false);
        Jwt jwt = jwtWithClaims(Map.of("aud", List.of("other-api")));
        assertThat(validator.validate(jwt).hasErrors()).isFalse();
    }

    private static Jwt jwtWithClaims(Map<String, Object> claims) {
        return new Jwt("tok", Instant.now(), Instant.now().plusSeconds(300), Map.of("alg", "RS256"), claims);
    }
}
