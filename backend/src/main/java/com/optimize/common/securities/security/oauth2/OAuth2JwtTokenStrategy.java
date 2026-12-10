package com.optimize.common.securities.security.oauth2;

import com.optimize.common.securities.security.facade.AuthSource;
import com.optimize.common.securities.security.facade.AuthenticatedTokenResult;
import com.optimize.common.securities.security.facade.JwtHeaderInspector;
import com.optimize.common.securities.security.facade.OAuth2ProviderType;
import com.optimize.common.securities.security.facade.SecurityAuthProperties;
import com.optimize.common.securities.security.facade.TokenValidationStrategy;
import com.optimize.common.securities.security.services.UserDetailsImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Stratégie de validation des jetons OAuth2 / OIDC asymétriques (RS256/ES256...)
 * fonctionnant indifféremment avec un IdP externe (Keycloak) ou le serveur d'autorisation embarqué.
 */
@Component
@Order(10)
public class OAuth2JwtTokenStrategy implements TokenValidationStrategy {

    private static final Logger log = LoggerFactory.getLogger(OAuth2JwtTokenStrategy.class);

    private final SecurityAuthProperties properties;
    private final ObjectProvider<JwtDecoder> oauth2JwtDecoderProvider;
    private final ObjectProvider<OAuth2AuthorizationService> authorizationServiceProvider;
    private final OAuth2LocalUserResolver localUserResolver;

    public OAuth2JwtTokenStrategy(
            SecurityAuthProperties properties,
            @Qualifier("elykiaOAuth2JwtDecoder") ObjectProvider<JwtDecoder> oauth2JwtDecoderProvider,
            ObjectProvider<OAuth2AuthorizationService> authorizationServiceProvider,
            OAuth2LocalUserResolver localUserResolver) {
        this.properties = properties;
        this.oauth2JwtDecoderProvider = oauth2JwtDecoderProvider;
        this.authorizationServiceProvider = authorizationServiceProvider;
        this.localUserResolver = localUserResolver;
    }

    @Override
    public boolean supports(JwtHeaderInspector.JwtHeaderHint hint) {
        if (!properties.isOAuth2Enabled() || hint == null || !hint.isAsymmetric()) {
            return false;
        }
        return properties.getOauth2().getAllowedJwsAlgorithms().contains(hint.algorithm());
    }

    @Override
    public Optional<AuthenticatedTokenResult> validate(String rawToken) {
        JwtDecoder decoder = oauth2JwtDecoderProvider.getIfAvailable();
        if (decoder == null) {
            log.error("OAuth2 mode is active but no elykiaOAuth2JwtDecoder bean is available");
            return Optional.empty();
        }
        try {
            Jwt jwt = decoder.decode(rawToken);
            if (properties.isEmbeddedOAuth2Active() && isEmbeddedTokenRevoked(rawToken)) {
                log.warn("Rejected revoked embedded OAuth2 access token jti={}", jwt.getId());
                return Optional.empty();
            }

            UserDetailsImpl userDetails = localUserResolver.resolve(jwt);
            UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                    userDetails,
                    null,
                    userDetails.getAuthorities()
            );

            AuthSource source = properties.getOauth2().getProvider() == OAuth2ProviderType.EMBEDDED
                    ? AuthSource.OAUTH2_EMBEDDED
                    : AuthSource.OAUTH2_EXTERNAL;

            String issuer = jwt.getIssuer() != null ? jwt.getIssuer().toString() : null;
            return Optional.of(new AuthenticatedTokenResult(
                    authentication,
                    source,
                    issuer,
                    jwt.getSubject(),
                    jwt.getId(),
                    jwt.getExpiresAt()
            ));
        } catch (JwtException ex) {
            log.warn("Invalid OAuth2 JWT token: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    private boolean isEmbeddedTokenRevoked(String rawToken) {
        OAuth2AuthorizationService service = authorizationServiceProvider.getIfAvailable();
        if (service == null) {
            return false;
        }
        OAuth2Authorization authorization = service.findByToken(rawToken, OAuth2TokenType.ACCESS_TOKEN);
        if (authorization == null) {
            return false;
        }
        OAuth2Authorization.Token<?> token = authorization.getAccessToken();
        return token != null && token.isInvalidated();
    }
}
