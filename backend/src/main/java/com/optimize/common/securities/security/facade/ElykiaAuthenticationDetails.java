package com.optimize.common.securities.security.facade;

import org.springframework.security.web.authentication.WebAuthenticationDetails;

import java.time.Instant;

/**
 * Détails d'authentification enrichis attachés à {@code Authentication#getDetails()} pour audit et traçabilité.
 */
public record ElykiaAuthenticationDetails(
        WebAuthenticationDetails webDetails,
        AuthSource authSource,
        String issuer,
        String subject,
        String tokenId,
        Instant expiresAt
) {
}
