package com.optimize.common.securities.security.facade;

import org.springframework.security.core.Authentication;

/**
 * Port interne de révocation OAuth2 implémenté par l'adaptateur actif (EXTERNAL ou EMBEDDED).
 */
public interface OAuth2TokenRevocationHandler {

    void revoke(Authentication authentication, String refreshToken);

    /**
     * Coupe toutes les autorisations OAuth2 encore ouvertes pour ce compte
     * (suspension, désactivation). Distinct du logout, qui ne connaît qu'un jeton.
     */
    void revokeAllForPrincipal(String principalName);

    String resolveEndSessionUrl(String idTokenHint, String postLogoutRedirectUri);
}
