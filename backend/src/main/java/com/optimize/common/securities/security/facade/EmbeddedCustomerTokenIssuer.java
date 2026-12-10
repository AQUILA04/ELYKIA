package com.optimize.common.securities.security.facade;

import org.springframework.security.core.Authentication;

/**
 * Port interne d'émission de tokens RS256 OAuth2 pour l'Espace Client en mode EMBEDDED.
 */
public interface EmbeddedCustomerTokenIssuer {

    IssuedTokenPair issueForCustomer(Authentication authentication);

    IssuedTokenPair refreshForCustomer(String refreshToken);
}
