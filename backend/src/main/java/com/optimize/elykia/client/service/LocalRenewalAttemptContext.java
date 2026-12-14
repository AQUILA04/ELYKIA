package com.optimize.elykia.client.service;

/**
 * Marqueur CH-05 A porté par l'en-tête {@code X-Local-Renewal-Attempt-Id}.
 */
public final class LocalRenewalAttemptContext {

    public static final String HEADER = "X-Local-Renewal-Attempt-Id";

    private static final ThreadLocal<String> CURRENT = new ThreadLocal<>();

    private LocalRenewalAttemptContext() {
    }

    public static void set(String attemptId) {
        CURRENT.set(attemptId);
    }

    public static String get() {
        return CURRENT.get();
    }

    public static void clear() {
        CURRENT.remove();
    }
}
