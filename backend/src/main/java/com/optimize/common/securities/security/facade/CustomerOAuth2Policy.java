package com.optimize.common.securities.security.facade;

/**
 * Politique d'authentification appliquée au canal Espace Client (Téléphone + OTP SMS + PIN).
 */
public enum CustomerOAuth2Policy {
    /**
     * Préserve l'UX Téléphone+OTP+PIN : en mode EMBEDDED, émet des tokens RS256 signés par
     * le même JWKSource (avec refresh token révocable). En mode EXTERNAL, retombe sur
     * LOCAL_PIN_COMPAT si allowCustomerPinLocalJwt est actif.
     */
    EMBEDDED_TOKEN_EXCHANGE,
    /** Autorise les comptes profil CLIENT à conserver leur flux OTP+PIN local même en mode OAUTH2. */
    LOCAL_PIN_COMPAT,
    /** Bascule l'Espace Client sur le flux OIDC Authorization Code + PKCE (IdP configuré pour les clients). */
    OIDC_PKCE
}
