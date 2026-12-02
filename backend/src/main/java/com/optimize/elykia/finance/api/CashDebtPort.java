package com.optimize.elykia.finance.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Dette de caisse ouverte depuis un écart décidé. Implémenté par le module vente. */
public interface CashDebtPort {

    String openShortage(String commercialUsername, LocalDate businessDate, BigDecimal amount, String note);
}
