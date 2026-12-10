package com.optimize.common.securities.security.facade;

import org.springframework.security.core.Authentication;

/**
 * Port interne de révocation OAuth2 implémenté par l'adaptateur actif (EXTERNAL ou EMBEDDED).
 */
public interface OAuth2TokenRevocationHandler {

    void revoke(Authentication authentication, String refreshToken);

    String resolveEndSessionUrl(String idTokenHint, String postLogoutRedirectUri);
}
