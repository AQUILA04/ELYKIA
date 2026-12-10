package com.optimize.common.securities.security.facade;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Réponse de déconnexion renvoyée par {@code POST /api/auth/logout}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record LogoutResponse(
        boolean loggedOut,
        AuthMode activeMode,
        String endSessionUrl
) {
}
