package com.optimize.elykia.finance.api;

import java.math.BigDecimal;

/** Montants d'une journée commerciale. {@code recorded} est faux tant qu'aucune ligne de registre n'existe. */
public record CommercialCashDayAmounts(BigDecimal due, BigDecimal deposited, boolean recorded) {

    public static CommercialCashDayAmounts absent() {
        return new CommercialCashDayAmounts(BigDecimal.ZERO, BigDecimal.ZERO, false);
    }
}
