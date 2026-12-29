package com.optimize.elykia.finance.event;

import java.time.LocalDate;

/** La journée de caisse d'une agence vient d'être close. */
public record FinanceDayClosedEvent(Long agencyId, LocalDate businessDate) {
}
