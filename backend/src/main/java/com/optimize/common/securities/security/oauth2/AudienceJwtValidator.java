package com.optimize.common.securities.security.oauth2;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Validateur strict d'audience ({@code aud}, avec repli optionnel {@code azp} pour Keycloak)
 * empêchant l'utilisation d'un jeton destiné à un autre client/API.
 */
public class AudienceJwtValidator implements OAuth2TokenValidator<Jwt> {

    private static final OAuth2Error INVALID_AUDIENCE = new OAuth2Error(
            "invalid_token",
            "L'audience du jeton OAuth2 n'est pas autorisée pour cette API.",
            null
    );

    private final Set<String> expectedAudiences;
    private final boolean enforceAudience;
    private final boolean allowAzpFallback;

    public AudienceJwtValidator(Collection<String> expectedAudiences, boolean enforceAudience, boolean allowAzpFallback) {
        this.expectedAudiences = new HashSet<>();
        if (expectedAudiences != null) {
            for (String aud : expectedAudiences) {
                if (StringUtils.hasText(aud)) {
                    this.expectedAudiences.add(aud.trim());
                }
            }
        }
        this.enforceAudience = enforceAudience;
        this.allowAzpFallback = allowAzpFallback;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        if (!enforceAudience || expectedAudiences.isEmpty()) {
            return OAuth2TokenValidatorResult.success();
        }
        List<String> audiences = jwt.getAudience();
        if (audiences != null) {
            for (String aud : audiences) {
                if (expectedAudiences.contains(aud)) {
                    return OAuth2TokenValidatorResult.success();
                }
            }
        }
        if (allowAzpFallback) {
            String azp = jwt.getClaimAsString("azp");
            if (StringUtils.hasText(azp) && expectedAudiences.contains(azp.trim())) {
                return OAuth2TokenValidatorResult.success();
            }
        }
        return OAuth2TokenValidatorResult.failure(INVALID_AUDIENCE);
    }
}
