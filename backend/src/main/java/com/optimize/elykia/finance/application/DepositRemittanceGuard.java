package com.optimize.elykia.finance.application;

import java.time.LocalDate;

/** Empêche d'annuler un versement déjà compris dans une remise reçue. */
public interface DepositRemittanceGuard {

    void assertDepositCancellable(Long agencyId, LocalDate businessDate);
}
