package com.optimize.common.securities.security.oauth2;

import com.optimize.common.securities.security.facade.OAuth2TokenRevocationHandler;
import com.optimize.common.securities.security.facade.SecurityAuthProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Configuration de l'adaptateur OAuth2 externe (ex. Keycloak {@code auth.optimizesolux.com} ou tout IdP OIDC).
 * Activé uniquement lorsque {@code security.auth.mode != JWT} et {@code security.auth.oauth2.provider == EXTERNAL}.
 */
@Configuration
@ConditionalOnExpression(
        "!'JWT'.equalsIgnoreCase('${security.auth.mode:HYBRID}') " +
        "and 'EXTERNAL'.equalsIgnoreCase('${security.auth.oauth2.provider:EMBEDDED}')"
)
public class ExternalOAuth2Config {

    private static final Logger log = LoggerFactory.getLogger(ExternalOAuth2Config.class);

    @Bean(name = "elykiaOAuth2JwtDecoder")
    public JwtDecoder externalOAuth2JwtDecoder(SecurityAuthProperties properties) {
        var oauth2 = properties.getOauth2();
        var external = oauth2.getExternal();

        NimbusJwtDecoder decoder;
        if (StringUtils.hasText(external.getJwkSetUri())) {
            var builder = NimbusJwtDecoder.withJwkSetUri(external.getJwkSetUri().trim());
            applyAllowedAlgorithms(builder, oauth2.getAllowedJwsAlgorithms());
            decoder = builder.build();
        } else if (StringUtils.hasText(external.getIssuerUri())) {
            decoder = NimbusJwtDecoder.withIssuerLocation(external.getIssuerUri().trim()).build();
        } else {
            throw new IllegalStateException("SECURITY_OAUTH2_ISSUER_URI ou SECURITY_OAUTH2_JWK_SET_URI requis en mode EXTERNAL.");
        }

        List<OAuth2TokenValidator<Jwt>> validators = new ArrayList<>();
        validators.add(new JwtTimestampValidator(Duration.ofSeconds(Math.max(0L, oauth2.getClockSkewSeconds()))));
        if (StringUtils.hasText(external.getIssuerUri())) {
            validators.add(new JwtIssuerValidator(external.getIssuerUri().trim()));
        }
        validators.add(new AudienceJwtValidator(
                oauth2.getExpectedAudiences(),
                oauth2.isEnforceAudience(),
                oauth2.isAllowAzpAsAudienceFallback()
        ));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(validators));
        log.info("Configured External OAuth2 JwtDecoder (issuer={}, jwkSetUri={}, enforceAudience={})",
                external.getIssuerUri(), external.getJwkSetUri(), oauth2.isEnforceAudience());
        return decoder;
    }

    @Bean
    public OAuth2TokenRevocationHandler externalOAuth2RevocationHandler(SecurityAuthProperties properties) {
        RestClient restClient = RestClient.create();
        return new OAuth2TokenRevocationHandler() {
            @Override
            public void revoke(Authentication authentication, String refreshToken) {
                var external = properties.getOauth2().getExternal();
                if (!StringUtils.hasText(refreshToken) || !StringUtils.hasText(external.getRevocationUri())) {
                    return;
                }
                revokeExternalToken(refreshToken);
            }

            @Override
            public void revokeAllForPrincipal(String principalName) {
                if (!StringUtils.hasText(principalName)) {
                    throw new IllegalArgumentException("Le compte OAuth2 à révoquer est obligatoire.");
                }
                // L'IdP externe ne liste pas les jetons par principal. Le compte local
                // désactivé est déjà refusé par OAuth2LocalUserResolver ; le logout
                // révoque le jeton présenté quand il est connu.
            }

            private void revokeExternalToken(String refreshToken) {
                var external = properties.getOauth2().getExternal();
                if (!StringUtils.hasText(refreshToken) || !StringUtils.hasText(external.getRevocationUri())) {
                    return;
                }
                try {
                    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
                    form.add("token", refreshToken);
                    form.add("token_type_hint", "refresh_token");
                    if (StringUtils.hasText(external.getWebClientId())) {
                        form.add("client_id", external.getWebClientId());
                    }
                    restClient.post()
                            .uri(external.getRevocationUri().trim())
                            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                            .body(form)
                            .retrieve()
                            .toBodilessEntity();
                } catch (Exception ex) {
                    log.warn("Best-effort RFC 7009 token revocation failed against external IdP: {}", ex.getMessage());
                }
            }

            @Override
            public String resolveEndSessionUrl(String idTokenHint, String postLogoutRedirectUri) {
                var external = properties.getOauth2().getExternal();
                String baseEndSession = external.getEndSessionUri();
                if (!StringUtils.hasText(baseEndSession) && StringUtils.hasText(external.getIssuerUri())) {
                    baseEndSession = stripTrailingSlash(external.getIssuerUri()) + "/protocol/openid-connect/logout";
                }
                if (!StringUtils.hasText(baseEndSession)) {
                    return null;
                }
                UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(baseEndSession.trim());
                if (StringUtils.hasText(idTokenHint)) {
                    builder.queryParam("id_token_hint", idTokenHint);
                }
                if (StringUtils.hasText(postLogoutRedirectUri)) {
                    builder.queryParam("post_logout_redirect_uri", postLogoutRedirectUri);
                }
                return builder.build().toUriString();
            }
        };
    }

    private void applyAllowedAlgorithms(NimbusJwtDecoder.JwkSetUriJwtDecoderBuilder builder, List<String> allowed) {
        if (allowed == null || allowed.isEmpty()) {
            builder.jwsAlgorithm(SignatureAlgorithm.RS256);
            return;
        }
        builder.jwsAlgorithms(algorithms -> {
            algorithms.clear();
            for (String alg : allowed) {
                SignatureAlgorithm parsed = SignatureAlgorithm.from(alg);
                if (parsed != null) {
                    algorithms.add(parsed);
                }
            }
            if (algorithms.isEmpty()) {
                algorithms.add(SignatureAlgorithm.RS256);
            }
        });
    }

    private static String stripTrailingSlash(String url) {
        String trimmed = url.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }
}
