package com.optimize.common.securities.security.facade;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Contrat public renvoyé par {@code GET /api/auth/config} permettant aux clients (Web, Mobile, Espace Client)
 * d'adapter dynamiquement leur parcours de connexion (JWT, HYBRID, OAUTH2) sans exposer aucun secret.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AuthClientDiscoveryResponse(
        AuthMode mode,
        OAuth2ProviderType provider,
        boolean legacyPasswordLoginEnabled,
        boolean oauth2Enabled,
        CustomerOAuth2Policy customerOAuth2Policy,
        OAuth2ClientEndpoints oauth2
) {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record OAuth2ClientEndpoints(
            String issuer,
            String authorizationEndpoint,
            String tokenEndpoint,
            String endSessionEndpoint,
            String revocationEndpoint,
            String clientId,
            String scopes,
            boolean pkceRequired,
            String codeChallengeMethod,
            String responseType
    ) {
    }
}
