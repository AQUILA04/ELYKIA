package com.optimize.common.securities.security.facade;

/**
 * Mode d'authentification actif pour l'application ELYKIA.
 */
public enum AuthMode {
    /** Mode historique HS256 JWT (défaut rétrocompatible). */
    JWT,
    /** Mode OAuth2 / OIDC pur : les endpoints legacy /signin et /refreshtoken sont désactivés. */
    OAUTH2,
    /** Mode transition sans coupure : accepte simultanément les jetons JWT legacy et OAuth2. */
    HYBRID
}
