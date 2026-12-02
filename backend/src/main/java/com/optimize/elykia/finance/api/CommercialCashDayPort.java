package com.optimize.elykia.finance.api;

import java.time.LocalDate;

/**
 * Lecture de la journée commerciale pour la clôture des ventes et le cockpit.
 * Une journée non versée est {@code OPEN} ou {@code GAP_PENDING}.
 */
public interface CommercialCashDayPort {

    long unsettled(Long agencyId, LocalDate businessDate);

    CommercialCashDayAmounts amounts(String commercialUsername, LocalDate businessDate);
}
