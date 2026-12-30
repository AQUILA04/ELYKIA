package com.optimize.elykia.customer.application;

import com.optimize.elykia.tontine.domain.TontineMoney;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CustomerTontineProgressMathTest {

    @Test
    void packGaugeUsesNetOverPackPriceNotElapsedTime() {
        assertEquals(50, CustomerTontineProgressService.packProgressPercent(
                new BigDecimal("40000.00"), new BigDecimal("80000.00")));
    }

    @Test
    void packGaugeIsZeroWhenPackPriceIsMissing() {
        assertEquals(0, CustomerTontineProgressService.packProgressPercent(
                new BigDecimal("10000.00"), TontineMoney.ZERO));
    }

    @Test
    void freeFormulaGaugeUsesValidatedMonthsOverRealSessionLength() {
        assertEquals(45, CustomerTontineProgressService.sessionMonthProgressPercent(5, 11));
    }

    @Test
    void clientPercentNeverGivesAwayTheNetBalance() {
        java.math.BigDecimal price = new java.math.BigDecimal("10000");
        // Total cotisé 6 000 : le pourcentage suit le total, pas le net.
        assertEquals(60, CustomerTontineProgressService.clientProgressPercent(
                new java.math.BigDecimal("6000"), price, false));
        // Total au-dessus du prix mais net insuffisant : jamais « 100 % ».
        assertEquals(99, CustomerTontineProgressService.clientProgressPercent(
                new java.math.BigDecimal("10200"), price, false));
        assertEquals(100, CustomerTontineProgressService.clientProgressPercent(
                new java.math.BigDecimal("10400"), price, true));
    }
}
