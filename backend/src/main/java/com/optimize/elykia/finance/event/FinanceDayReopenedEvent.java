package com.optimize.elykia.finance.event;

import java.time.LocalDate;

/** La journée de caisse d'une agence vient d'être rouverte. */
public record FinanceDayReopenedEvent(Long agencyId, LocalDate businessDate) {
}
