package com.optimize.elykia.finance.domain;

import java.security.SecureRandom;
import java.util.regex.Pattern;

/** Code de reçu {@code ELY-XXXX-XXXX}. Même format que les autres pièces Elykia. */
public final class FinanceAuthenticityCodes {

    public static final Pattern PATTERN = Pattern.compile("ELY-[0-9A-F]{4}-[0-9A-F]{4}");

    private static final SecureRandom RANDOM = new SecureRandom();

    private FinanceAuthenticityCodes() {
    }

    public static String generate() {
        byte[] bytes = new byte[4];
        RANDOM.nextBytes(bytes);
        StringBuilder hex = new StringBuilder(8);
        for (byte value : bytes) {
            hex.append(String.format("%02X", value & 0xFF));
        }
        return "ELY-" + hex.substring(0, 4) + "-" + hex.substring(4);
    }

    public static boolean matches(String code) {
        return code != null && PATTERN.matcher(code.trim().toUpperCase()).matches();
    }

    public static String normalize(String code) {
        return code == null ? "" : code.trim().toUpperCase();
    }
}
