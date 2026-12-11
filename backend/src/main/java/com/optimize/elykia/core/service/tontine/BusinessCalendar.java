package com.optimize.elykia.core.service.tontine;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Jour métier d'Elykia. L'activité est à Lomé (Togo), fuseau {@code Africa/Lome}
 * (UTC+0, sans heure d'été). Le fuseau de la JVM n'est pas utilisé.
 */
@Component
public class BusinessCalendar {

    public static final String DEFAULT_ZONE = "Africa/Lome";

    private final ZoneId zone;

    public BusinessCalendar(@Value("${elykia.business-timezone:Africa/Lome}") String zoneId) {
        this.zone = ZoneId.of(zoneId == null || zoneId.isBlank() ? DEFAULT_ZONE : zoneId.trim());
    }

    public LocalDate today() {
        return LocalDate.now(zone);
    }

    public ZoneId zone() {
        return zone;
    }
}
