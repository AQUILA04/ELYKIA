package com.optimize.elykia.finance.web.dto;

import com.optimize.elykia.finance.domain.FiscalYearStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Vues et requêtes de la clôture d'exercice. */
public final class FiscalYearViews {

    private FiscalYearViews() {
    }

    public record Years(List<Integer> years, int current) {
    }

    public record Check(String code, String label, boolean blocking, boolean passed, boolean manual,
                        String route, String confirmedBy, LocalDateTime confirmedAt) {
    }

    public record Agency(Long agencyId, String name, boolean closed, String closedBy, LocalDateTime closedAt,
                         String reopenReason, List<Check> checks) {
    }

    public record Overview(int year, FiscalYearStatus status, LocalDate lastWorkingDay, long daysToLastWorkingDay,
                           LocalDate complementaryStart, LocalDate complementaryEnd, String closedBy,
                           LocalDateTime closedAt, int agencyCount, int closedAgencyCount, List<Agency> agencies) {
    }

    public record Holiday(Long id, LocalDate date, String label) {
    }

    public record CheckRequest(boolean confirmed) {
    }

    public record ReasonRequest(String reason) {
    }

    public record SettingsRequest(LocalDate complementaryEnd) {
    }

    public record HolidayRequest(LocalDate date, String label) {
    }
}
