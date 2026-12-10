package com.optimize.common.securities.security.oauth2;

import com.optimize.common.securities.security.facade.AuthMode;
import com.optimize.common.securities.security.facade.AuthSource;
import com.optimize.common.securities.security.facade.AuthenticatedTokenResult;
import com.optimize.common.securities.security.facade.CustomerOAuth2Policy;
import com.optimize.common.securities.security.facade.JwtHeaderInspector;
import com.optimize.common.securities.security.facade.SecurityAuthProperties;
import com.optimize.common.securities.security.facade.TokenValidationStrategy;
import com.optimize.common.securities.security.jwt.JwtUtils;
import com.optimize.common.securities.security.services.UserDetailsImpl;
import com.optimize.common.securities.security.services.UserDetailsServiceImpl;
import com.optimize.common.securities.util.ProfilConstant;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;

/**
 * Stratégie de validation pour les jetons JWT HS256 existants.
 * Active en mode {@link AuthMode#JWT} et {@link AuthMode#HYBRID}, et optionnellement
 * limitée au profil {@code CLIENT} en mode {@code OAUTH2 + EXTERNAL} lorsque
 * {@code allowCustomerPinLocalJwt=true}.
 */
@Component
@Order(20)
@RequiredArgsConstructor
public class LegacyJwtTokenStrategy implements TokenValidationStrategy {

    private static final Logger log = LoggerFactory.getLogger(LegacyJwtTokenStrategy.class);

    private final JwtUtils jwtUtils;
    private final UserDetailsServiceImpl userDetailsService;
    private final SecurityAuthProperties properties;

    @Override
    public boolean supports(JwtHeaderInspector.JwtHeaderHint hint) {
        if (hint == null || !hint.isSymmetricHmac() || !"HS256".equals(hint.algorithm())) {
            return false;
        }
        return properties.isLegacyJwtEnabled() || isCustomerPinCompatOnly();
    }

    @Override
    public Optional<AuthenticatedTokenResult> validate(String rawToken) {
        if (!jwtUtils.validateJwtToken(rawToken)) {
            return Optional.empty();
        }
        String username = jwtUtils.getUserNameFromJwtToken(rawToken);
        UserDetails userDetails = userDetailsService.loadUserByUsername(username);

        // En mode OAUTH2 pur + compatibilité PIN client : interdire strictement tout compte non-CLIENT en HS256
        if (isCustomerPinCompatOnly()) {
            if (!(userDetails instanceof UserDetailsImpl details)
                    || !ProfilConstant.CLIENT_PROFIL.equalsIgnoreCase(details.getProfil())) {
                log.warn("Rejected legacy HS256 JWT for non-CLIENT account username={} while mode=OAUTH2", username);
                return Optional.empty();
            }
        }

        Instant expiresAt = jwtUtils.getExpirationFromJwtToken(rawToken);
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                userDetails,
                null,
                userDetails.getAuthorities()
        );
        return Optional.of(new AuthenticatedTokenResult(
                authentication,
                AuthSource.LEGACY_JWT,
                "elykia-legacy-jwt",
                username,
                null,
                expiresAt
        ));
    }

    private boolean isCustomerPinCompatOnly() {
        if (properties.getMode() != AuthMode.OAUTH2 || !properties.isAllowCustomerPinLocalJwt()) {
            return false;
        }
        CustomerOAuth2Policy policy = properties.getCustomerOauth2Policy();
        if (policy == CustomerOAuth2Policy.LOCAL_PIN_COMPAT) {
            return true;
        }
        return properties.isExternalOAuth2Active() && policy != CustomerOAuth2Policy.OIDC_PKCE;
    }
}
