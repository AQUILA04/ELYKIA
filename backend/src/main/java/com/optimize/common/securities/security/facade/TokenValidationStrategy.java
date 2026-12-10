package com.optimize.common.securities.security.facade;

import java.util.Optional;

/**
 * Stratégie pluggable de validation d'un jeton Bearer (Legacy JWT HS256 vs OAuth2 asymétrique RS256/ES256).
 */
public interface TokenValidationStrategy {

    /**
     * Détermine si cette stratégie accepte de traiter un jeton dont l'en-tête JOSE est {@code hint}.
     */
    boolean supports(JwtHeaderInspector.JwtHeaderHint hint);

    /**
     * Valide le jeton et construit une {@code Authentication} portant {@code UserDetailsImpl} comme principal.
     */
    Optional<AuthenticatedTokenResult> validate(String rawToken);
}
