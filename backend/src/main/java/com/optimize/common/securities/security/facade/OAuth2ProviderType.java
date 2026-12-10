package com.optimize.common.securities.security.facade;

/**
 * Fournisseur OAuth2 / OIDC actif derrière la façade lorsque le mode est OAUTH2 ou HYBRID.
 */
public enum OAuth2ProviderType {
    /** Fournisseur OIDC externe (ex. Keycloak auth.optimizesolux.com) : ELYKIA agit en Resource Server. */
    EXTERNAL,
    /** Spring Authorization Server embarqué dans ELYKIA (OAuth 2.1, PKCE S256, RS256/JWKS). */
    EMBEDDED
}
