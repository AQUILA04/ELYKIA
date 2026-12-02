package com.optimize.elykia.shared.time;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;

/**
 * Horloges fixes pour les tests. Un test qui dépend d'une date la fixe ici au lieu de lire l'horloge du système :
 * il passe alors à n'importe quel moment de l'année, y compris hors de la période réelle (par exemple la session
 * annuelle de tontine, du 1er février au 30 novembre).
 */
public final class FixedClocks {

    /** Un jour ordinaire au milieu de la session annuelle de tontine. */
    public static final LocalDate MID_SESSION_DAY = LocalDate.of(2026, 6, 15);

    private FixedClocks() {
    }

    public static Clock at(LocalDate day) {
        return Clock.fixed(day.atTime(LocalTime.of(10, 0)).toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
    }

    public static Clock at(String isoInstant) {
        return Clock.fixed(Instant.parse(isoInstant), ZoneOffset.UTC);
    }
}
