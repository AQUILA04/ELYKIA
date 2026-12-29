package com.optimize.elykia.finance.event;

import java.time.LocalDate;

/**
 * Un versement a été reçu ou annulé.
 *
 * @param commercialUsername commercial dont les encaissements sont concernés
 * @param earliestDate       plus ancienne journée d'encaissement touchée
 */
public record CashDepositChangedEvent(String commercialUsername, LocalDate earliestDate) {}
