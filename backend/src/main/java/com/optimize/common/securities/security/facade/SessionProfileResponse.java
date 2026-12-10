package com.optimize.common.securities.security.facade;

import java.util.List;

/**
 * Profil de session ELYKIA hydraté depuis la BDD locale via {@code GET /api/auth/me}.
 * Aligné sur le contrat historique de {@code JwtResponse} pour assurer une hydratation
 * transparente des clients Web et Mobile après le callback OAuth2 PKCE.
 */
public record SessionProfileResponse(
        Long id,
        String username,
        String email,
        List<String> roles,
        String profil,
        Long agencyId,
        boolean deviceRestrictionActive,
        boolean mustChangePassword,
        AuthSource authSource,
        AuthMode activeMode
) {
}
