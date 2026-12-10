package com.optimize.common.securities.security.facade;

import org.springframework.security.core.Authentication;

import java.time.Instant;

/**
 * Résultat normalisé d'une authentification par jeton Bearer (JWT legacy ou OAuth2).
 */
public record AuthenticatedTokenResult(
        Authentication authentication,
        AuthSource source,
        String issuer,
        String subject,
        String tokenId,
        Instant expiresAt
) {
}
