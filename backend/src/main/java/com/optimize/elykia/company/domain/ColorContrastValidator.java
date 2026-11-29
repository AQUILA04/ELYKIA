package com.optimize.elykia.company.domain;

import com.optimize.common.entities.exception.CustomValidationException;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * WCAG 2.1 contrast ratio validator for enterprise brand color charts.
 * Ensures primary brand color and navigation text remain legible (minimum 4.5:1 ratio).
 */
public final class ColorContrastValidator {

    public static final double MIN_CONTRAST_RATIO = 4.5;
    private static final String WHITE_HEX = "#ffffff";
    private static final Pattern HEX_PATTERN = Pattern.compile("^#[0-9a-fA-F]{6}$");

    private ColorContrastValidator() {
    }

    public static double relativeLuminance(String hex) {
        if (hex == null || !HEX_PATTERN.matcher(hex.trim()).matches()) {
            throw new CustomValidationException("Couleur hexadécimale invalide : " + hex);
        }
        String clean = hex.trim().substring(1);
        double r = linearizeChannel(Integer.parseInt(clean.substring(0, 2), 16));
        double g = linearizeChannel(Integer.parseInt(clean.substring(2, 4), 16));
        double b = linearizeChannel(Integer.parseInt(clean.substring(4, 6), 16));
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    public static double contrastRatio(String hexA, String hexB) {
        double lumA = relativeLuminance(hexA);
        double lumB = relativeLuminance(hexB);
        double lighter = Math.max(lumA, lumB);
        double darker = Math.min(lumA, lumB);
        return (lighter + 0.05) / (darker + 0.05);
    }

    public static void validatePaletteContrast(
            String primaryColor,
            String sidebarBgColor,
            String sidebarTextColor
    ) {
        double primaryVsWhite = contrastRatio(primaryColor, WHITE_HEX);
        if (primaryVsWhite < MIN_CONTRAST_RATIO) {
            throw new CustomValidationException(String.format(
                    Locale.ROOT,
                    "La couleur primaire (%s) n'offre pas un contraste suffisant avec le blanc (%.2f:1, minimum requis : %.1f:1).",
                    primaryColor,
                    primaryVsWhite,
                    MIN_CONTRAST_RATIO
            ));
        }

        double navContrast = contrastRatio(sidebarTextColor, sidebarBgColor);
        if (navContrast < MIN_CONTRAST_RATIO) {
            throw new CustomValidationException(String.format(
                    Locale.ROOT,
                    "Le contraste entre le texte de navigation (%s) et son fond (%s) est insuffisant (%.2f:1, minimum requis : %.1f:1).",
                    sidebarTextColor,
                    sidebarBgColor,
                    navContrast,
                    MIN_CONTRAST_RATIO
            ));
        }
    }

    private static double linearizeChannel(int channel) {
        double s = channel / 255.0;
        return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
    }
}
