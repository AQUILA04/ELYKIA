package com.optimize.common.securities.security.facade;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.Base64;

/**
 * Validateur fail-fast exécuté au démarrage pour prévenir toute configuration de sécurité fragile
 * (ex. mode EMBEDDED en prod sans clé RSA persistée, ou EXTERNAL sans issuer/JWKS).
 */
@Component
@RequiredArgsConstructor
public class SecurityAuthConfigurationValidator {

    private static final Logger log = LoggerFactory.getLogger(SecurityAuthConfigurationValidator.class);

    private final SecurityAuthProperties properties;
    private final Environment environment;

    @Value("${bezkoder.app.jwtSecret:}")
    private String jwtSecret;

    @PostConstruct
    public void validate() {
        boolean isProd = Arrays.stream(environment.getActiveProfiles())
                .anyMatch(profile -> "prod".equalsIgnoreCase(profile));

        log.info("Security Auth Facade initialized: mode={}, oauth2Provider={}, customerPolicy={}",
                properties.getMode(),
                properties.isOAuth2Enabled() ? properties.getOauth2().getProvider() : "N/A",
                properties.getCustomerOauth2Policy());

        if (properties.isLegacyJwtEnabled()) {
            validateJwtSecret(isProd);
        }

        if (properties.isExternalOAuth2Active()) {
            var ext = properties.getOauth2().getExternal();
            if (!StringUtils.hasText(ext.getIssuerUri()) && !StringUtils.hasText(ext.getJwkSetUri())) {
                throw new IllegalStateException(
                        "Configuration OAuth2 EXTERNAL invalide : SECURITY_OAUTH2_ISSUER_URI ou SECURITY_OAUTH2_JWK_SET_URI doit être défini.");
            }
        }

        if (properties.isEmbeddedOAuth2Active()) {
            var emb = properties.getOauth2().getEmbedded();
            if (!StringUtils.hasText(emb.getIssuer())) {
                throw new IllegalStateException(
                        "Configuration OAuth2 EMBEDDED invalide : SECURITY_OAUTH2_EMBEDDED_ISSUER doit être défini.");
            }
            if (!StringUtils.hasText(emb.getJwkPrivateKeyPem())) {
                if (isProd || !emb.isAllowEphemeralKey()) {
                    throw new IllegalStateException(
                            "SECURITY_OAUTH2_JWK_PRIVATE_KEY_PEM est obligatoire lorsque security.auth.oauth2.provider=EMBEDDED : "
                                    + "chaque instance signerait sinon avec sa propre clé. En développement sur une seule instance, "
                                    + "SECURITY_OAUTH2_ALLOW_EPHEMERAL_KEY=true l'autorise.");
                }
                log.warn("Clé RSA éphémère autorisée : les jetons ne valent que pour cette instance et jusqu'à son arrêt.");
            }
        }
    }

    private void validateJwtSecret(boolean isProd) {
        if (!StringUtils.hasText(jwtSecret)) {
            if (isProd) {
                throw new IllegalStateException("JWT_SECRET est obligatoire lorsque le mode JWT ou HYBRID est actif.");
            }
            log.warn("JWT_SECRET non configuré (hors prod).");
            return;
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(jwtSecret.trim());
            if (decoded.length < 32) {
                log.warn("JWT_SECRET décodé fait {} octets (< 32 octets recommandés pour HS256).", decoded.length);
            }
        } catch (IllegalArgumentException ex) {
            log.warn("JWT_SECRET n'est pas en Base64 standard.");
        }
    }
}
