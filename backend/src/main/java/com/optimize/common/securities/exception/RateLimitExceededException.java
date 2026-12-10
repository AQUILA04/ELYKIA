package com.optimize.common.securities.exception;

/**
 * Levée lorsqu'un client dépasse le quota de tentatives d'authentification autorisé.
 */
public class RateLimitExceededException extends RuntimeException {

    public static final String ERROR_CODE = "AUTH_RATE_LIMITED";

    private final long retryAfterSeconds;

    public RateLimitExceededException(String message, long retryAfterSeconds) {
        super(message);
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
