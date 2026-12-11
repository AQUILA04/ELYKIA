package com.optimize.elykia.core.service.tontine.allocation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TontineOrderCeilingTest {

    @Test
    void topUpNotYetInTheBalanceRaisesTheCeilingToTheOrder() {
        assertEquals(36_000.0, TontineOrderCeiling.effective(10_000, 5_000, 0, 31_000.0));
    }

    @Test
    void aTopUpAlreadyCountedIsNotAddedTwice() {
        assertEquals(36_000.0, TontineOrderCeiling.effective(10_000, 36_000, 31_000, 31_000.0));
    }

    @Test
    void anInsufficientTopUpLeavesTheOrderAboveTheCeiling() {
        assertEquals(25_000.0, TontineOrderCeiling.effective(10_000, 5_000, 0, 20_000.0));
    }

    @Test
    void projectedBalanceStillWinsWhenItIsHigher() {
        assertEquals(72_000.0, TontineOrderCeiling.effective(72_000, 5_000, 0, 3_000.0));
    }
}
