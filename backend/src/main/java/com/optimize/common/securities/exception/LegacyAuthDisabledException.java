package com.optimize.common.securities.exception;

/**
 * Levée lorsqu'un client tente d'utiliser les endpoints legacy (/api/auth/signin ou /refreshtoken)
 * alors que la plateforme est configurée en mode OAUTH2 strict.
 */
public class LegacyAuthDisabledException extends RuntimeException {

    public static final String ERROR_CODE = "AUTH_LEGACY_DISABLED";

    public LegacyAuthDisabledException(String message) {
        super(message);
    }
}
