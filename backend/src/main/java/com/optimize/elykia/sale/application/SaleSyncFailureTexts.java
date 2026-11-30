package com.optimize.elykia.sale.application;

import java.nio.charset.StandardCharsets;

/** Lecture du corps JSON d'une synchro refusée, sans faire échouer l'historique. */
public final class SaleSyncFailureTexts {

    private SaleSyncFailureTexts() {
    }

    public static String reference(byte[] body) {
        return clip(stringField(body, "reference"), 80);
    }

    public static String message(byte[] body) {
        String value = stringField(body, "message");
        if (value == null || value.isBlank()) {
            return "Requête refusée";
        }
        return clip(value, 500);
    }

    static String stringField(byte[] body, String field) {
        if (body == null || body.length == 0) {
            return null;
        }
        String text = new String(body, StandardCharsets.UTF_8);
        String key = "\"" + field + "\"";
        int at = text.indexOf(key);
        if (at < 0) {
            return null;
        }
        int colon = text.indexOf(':', at + key.length());
        if (colon < 0) {
            return null;
        }
        int start = text.indexOf('"', colon + 1);
        if (start < 0) {
            return null;
        }
        int end = text.indexOf('"', start + 1);
        if (end < 0) {
            return null;
        }
        return text.substring(start + 1, end);
    }

    private static String clip(String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }
}
