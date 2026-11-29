package com.optimize.elykia.shared.navigation;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Locale;

/**
 * Période d'un tableau de bord de module (sélecteur Aujourd'hui / Semaine / Mois).
 * La période court du premier jour inclus jusqu'à aujourd'hui inclus.
 */
public enum DashboardPeriod {
    DAY("aujourd'hui"),
    WEEK("cette semaine"),
    MONTH("ce mois-ci");

    private final String label;

    DashboardPeriod(String label) {
        this.label = label;
    }

    /** Valeur inconnue ou absente : le mois en cours. */
    public static DashboardPeriod parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return MONTH;
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return MONTH;
        }
    }

    public LocalDate startDate(LocalDate today) {
        return switch (this) {
            case DAY -> today;
            case WEEK -> today.with(DayOfWeek.MONDAY);
            case MONTH -> today.withDayOfMonth(1);
        };
    }

    public LocalDateTime startDateTime(LocalDate today) {
        return startDate(today).atStartOfDay();
    }

    /** Libellé à placer après un nom : « Ventes ce mois-ci ». */
    public String label() {
        return label;
    }
}
