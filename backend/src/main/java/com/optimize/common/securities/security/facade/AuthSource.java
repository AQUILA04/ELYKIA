package com.optimize.common.securities.security.facade;

/**
 * Origine cryptographique du jeton ayant authentifié la requête courante.
 */
public enum AuthSource {
    LEGACY_JWT,
    OAUTH2_EXTERNAL,
    OAUTH2_EMBEDDED
}
