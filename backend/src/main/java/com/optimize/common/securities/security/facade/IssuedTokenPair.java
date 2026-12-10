package com.optimize.common.securities.security.facade;

import java.time.Instant;

/**
 * Paire de jetons (access + refresh optionnel) émise par la façade de sécurité.
 */
public record IssuedTokenPair(
        String accessToken,
        String refreshToken,
        Instant expiresAt,
        AuthSource source
) {
}
