package com.optimize.elykia.tontine.application;

import java.time.LocalDate;

/**
 * Durée d'une session tontine en mois civils inclusifs.
 * Une session du 1er janvier au 30 novembre compte 11 mois, sans plafond à 10.
 */
public final class TontineSessionCalendar {

    private TontineSessionCalendar() {
    }

    public static int inclusiveMonthCount(LocalDate start, LocalDate end) {
        if (start == null || end == null || start.isAfter(end)) {
            return 0;
        }
        return (end.getYear() - start.getYear()) * 12
                + (end.getMonthValue() - start.getMonthValue())
                + 1;
    }

    /**
     * Mois restants à partir du jour métier, ou du début de session s'il est encore à venir.
     * Après la date de fin : 0.
     */
    public static int remainingMonths(LocalDate today, LocalDate sessionStart, LocalDate sessionEnd) {
        if (today == null || sessionStart == null || sessionEnd == null) {
            return 0;
        }
        LocalDate effectiveStart = today.isAfter(sessionStart) ? today : sessionStart;
        if (effectiveStart.isAfter(sessionEnd)) {
            return 0;
        }
        return inclusiveMonthCount(effectiveStart, sessionEnd);
    }
}
