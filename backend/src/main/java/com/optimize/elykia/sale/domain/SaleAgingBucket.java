package com.optimize.elykia.sale.domain;

import java.time.LocalDate;

/**
 * Tranches de la balance âgée. Le SQL de {@code SalePortfolioService} reprend les mêmes bornes.
 */
public enum SaleAgingBucket {
    CURRENT,
    DAYS_1_7,
    DAYS_8_30,
    DAYS_31_90,
    DAYS_OVER_90;

    public static SaleAgingBucket of(LocalDate expectedEnd, LocalDate today) {
        if (expectedEnd == null || !expectedEnd.isBefore(today)) {
            return CURRENT;
        }
        long days = today.toEpochDay() - expectedEnd.toEpochDay();
        if (days <= 7) {
            return DAYS_1_7;
        }
        if (days <= 30) {
            return DAYS_8_30;
        }
        if (days <= 90) {
            return DAYS_31_90;
        }
        return DAYS_OVER_90;
    }

    public boolean countsInPar30() {
        return this == DAYS_31_90 || this == DAYS_OVER_90;
    }
}
