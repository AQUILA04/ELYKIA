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
}
