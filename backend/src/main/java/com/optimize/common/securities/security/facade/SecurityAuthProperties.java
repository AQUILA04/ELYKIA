package com.optimize.common.securities.security.facade;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Propriétés de la façade d'authentification (switch JWT <-> OAuth2, External IdP & Embedded SAS).
 */
@Component
@ConfigurationProperties(prefix = "security.auth")
@Getter
@Setter
public class SecurityAuthProperties {

    private AuthMode mode = AuthMode.HYBRID;

    private CustomerOAuth2Policy customerOauth2Policy = CustomerOAuth2Policy.EMBEDDED_TOKEN_EXCHANGE;

    /**
     * En mode OAUTH2 + EXTERNAL, autorise les jetons locaux uniquement pour le profil CLIENT
     * afin de préserver l'UX Téléphone + OTP SMS + PIN sans compte employé sur Keycloak.
     */
    private boolean allowCustomerPinLocalJwt = true;

    /** Rotation stricte du refresh token sur /api/auth/refreshtoken en mode JWT/HYBRID. */
    private boolean rotateLegacyRefreshToken = true;

    private RateLimitProperties rateLimit = new RateLimitProperties();

    private OAuth2Properties oauth2 = new OAuth2Properties();

    public boolean isLegacyJwtEnabled() {
        return mode == AuthMode.JWT || mode == AuthMode.HYBRID;
    }

    public boolean isOAuth2Enabled() {
        return mode == AuthMode.OAUTH2 || mode == AuthMode.HYBRID;
    }

    public boolean isEmbeddedOAuth2Active() {
        return isOAuth2Enabled() && oauth2.getProvider() == OAuth2ProviderType.EMBEDDED;
    }

    public boolean isExternalOAuth2Active() {
        return isOAuth2Enabled() && oauth2.getProvider() == OAuth2ProviderType.EXTERNAL;
    }

    @Getter
    @Setter
    public static class RateLimitProperties {
        private boolean enabled = true;
        private int maxAttempts = 10;
        private long windowSeconds = 300;
    }

    @Getter
    @Setter
    public static class OAuth2Properties {
        private OAuth2ProviderType provider = OAuth2ProviderType.EMBEDDED;
        private String principalClaim = "preferred_username";
        private List<String> fallbackClaims = new ArrayList<>(List.of("sub", "email"));
        private long clockSkewSeconds = 30L;
        private List<String> expectedAudiences = new ArrayList<>(List.of("elykia-api", "elykia-web", "elykia-mobile", "elykia-customer"));
        private boolean enforceAudience = true;
        private boolean allowAzpAsAudienceFallback = true;
        private List<String> allowedJwsAlgorithms = new ArrayList<>(List.of("RS256", "RS384", "RS512", "ES256", "ES384", "ES512"));
        private boolean allowEmailLookup = true;
        private boolean autoLinkSubject = true;
        private ExternalProperties external = new ExternalProperties();
        private EmbeddedProperties embedded = new EmbeddedProperties();
    }

    @Getter
    @Setter
    public static class ExternalProperties {
        private String issuerUri = "";
        private String jwkSetUri = "";
        private String authorizationUri = "";
        private String tokenUri = "";
        private String endSessionUri = "";
        private String revocationUri = "";
        private String webClientId = "elykia-web";
        private String mobileClientId = "elykia-mobile";
        private String customerClientId = "elykia-customer";
        private String scopes = "openid profile email";
    }

    @Getter
    @Setter
    public static class EmbeddedProperties {
        private String issuer = "http://localhost:8081";
        private long accessTokenTtlMinutes = 15L;
        private long refreshTokenTtlDays = 14L;
        private boolean reuseRefreshTokens = false;
        private boolean requirePkce = true;
        private String jwkPrivateKeyPem = "";
        /** Développement seulement : générer une clé au démarrage quand aucune n'est fournie. */
        private boolean allowEphemeralKey = false;
        private String jwkPreviousPublicKeyPem = "";
        private String jwkKeyId = "elykia-rsa-primary";
        private String jwkPreviousKeyId = "elykia-rsa-previous";
        private String webClientId = "elykia-web";
        private String mobileClientId = "elykia-mobile";
        private String customerClientId = "elykia-customer";
        private List<String> webRedirectUris = new ArrayList<>(List.of("http://localhost:4200/auth/callback"));
        private List<String> webPostLogoutRedirectUris = new ArrayList<>(List.of("http://localhost:4200/login"));
        private List<String> mobileRedirectUris = new ArrayList<>(List.of(
                "com.optimize.elykia://auth/callback",
                "http://localhost:8100/auth/callback"
        ));
        private List<String> mobilePostLogoutRedirectUris = new ArrayList<>(List.of(
                "com.optimize.elykia://auth/logout",
                "http://localhost:8100/login"
        ));
        private List<String> customerRedirectUris = new ArrayList<>(List.of(
                "com.optimize.elykia.customer://auth/callback",
                "http://localhost:8100/auth/callback"
        ));
        private List<String> customerPostLogoutRedirectUris = new ArrayList<>(List.of(
                "com.optimize.elykia.customer://auth/logout",
                "http://localhost:8100/auth"
        ));
        private String scopes = "openid profile email";
    }
}
