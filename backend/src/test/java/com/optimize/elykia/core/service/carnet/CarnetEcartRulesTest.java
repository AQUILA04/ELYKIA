package com.optimize.elykia.core.service.carnet;

import com.optimize.common.entities.exception.CustomValidationException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CarnetEcartRulesTest {

    @Test
    void creditSplit_capsImputedAtRemainingAndKeepsFullCashAsShortage() {
        CarnetEcartRules.CreditSplit split = CarnetEcartRules.creditSplit(1500d, 400d);

        assertEquals(400d, split.imputedOnCredit());
        assertEquals(1100d, split.reliquat());
        assertEquals(1500d, split.cash());
    }

    @Test
    void creditSplit_settledCreditBecomesReliquatOnly() {
        CarnetEcartRules.CreditSplit split = CarnetEcartRules.creditSplit(800d, 0d);

        assertEquals(0d, split.imputedOnCredit());
        assertEquals(800d, split.reliquat());
        assertEquals(800d, split.cash());
    }

    @Test
    void creditSplit_inverseDoesNotCreateAMise() {
        CarnetEcartRules.CreditSplit split = CarnetEcartRules.creditSplit(-200d, 500d);

        assertEquals(0d, split.cash());
        assertTrue(CarnetEcartRules.isNegative(-200d));
    }

    @Test
    void tontineOperationDate_currentMonthIsTodayAndPastMonthIsMonthEnd() {
        LocalDate today = LocalDate.of(2026, 10, 22);

        assertEquals(today, CarnetEcartRules.tontineOperationDate(2026, 10, today));
        assertEquals(LocalDate.of(2026, 3, 31), CarnetEcartRules.tontineOperationDate(2026, 3, today));
    }

    @Test
    void tontineOperationDate_rejectsAFutureMonth() {
        assertThrows(CustomValidationException.class,
                () -> CarnetEcartRules.tontineOperationDate(2026, 11, LocalDate.of(2026, 10, 22)));
    }

    @Test
    void planCreditInverse_cancelsOnlyTheLastRecoveryWhenItMatches() {
        CarnetEcartRules.CreditInversePlan plan = CarnetEcartRules.planCreditInverse(
                java.util.List.of(
                        new CarnetEcartRules.CreditRecoverySlice(2L, 500d, LocalDate.of(2026, 11, 20)),
                        new CarnetEcartRules.CreditRecoverySlice(1L, 300d, LocalDate.of(2026, 11, 10))),
                500d);

        assertEquals(java.util.List.of(2L), plan.cancelIds());
        assertEquals(0d, plan.recordedAmount());
    }

    @Test
    void planCreditInverse_cancelsSeveralAndRerecordsOverflow() {
        CarnetEcartRules.CreditInversePlan plan = CarnetEcartRules.planCreditInverse(
                java.util.List.of(
                        new CarnetEcartRules.CreditRecoverySlice(3L, 500d, LocalDate.of(2026, 11, 22)),
                        new CarnetEcartRules.CreditRecoverySlice(2L, 400d, LocalDate.of(2026, 11, 18))),
                700d);

        assertEquals(java.util.List.of(3L, 2L), plan.cancelIds());
        assertEquals(200d, plan.recordedAmount());
        assertEquals(LocalDate.of(2026, 11, 18), plan.recordedOn());
    }

    @Test
    void planCreditInverse_rejectsWhenRecoveriesDoNotCoverTheGap() {
        assertThrows(CustomValidationException.class, () -> CarnetEcartRules.planCreditInverse(
                java.util.List.of(new CarnetEcartRules.CreditRecoverySlice(1L, 100d, LocalDate.now())),
                500d));
    }

    @Test
    void planMonthReduction_cancelsTheNewestCollectionsAndKeepsTheRemainder() {
        java.util.List<CarnetEcartRules.ReductionStep> steps = CarnetEcartRules.planMonthReduction(
                java.util.List.of(
                        new CarnetEcartRules.MonthCollection(2L, 11_000d),
                        new CarnetEcartRules.MonthCollection(1L, 20_000d)),
                21_000d);

        assertEquals(2, steps.size());
        assertEquals(2L, steps.get(0).collectionId());
        assertEquals(0d, steps.get(0).keepAmount());
        assertEquals(1L, steps.get(1).collectionId());
        assertEquals(10_000d, steps.get(1).keepAmount());
    }

    @Test
    void planMonthReduction_refusesWhenCollectionsDoNotCoverTheExcess() {
        assertThrows(CustomValidationException.class, () -> CarnetEcartRules.planMonthReduction(
                java.util.List.of(new CarnetEcartRules.MonthCollection(8L, 31_000d)),
                40_000d));
    }

    @Test
    void constitutionGap_removesOpenFieldControlShortageOnce() {
        assertEquals(100d, CarnetEcartRules.constitutionGap(130d, 0d, 30d));
        assertEquals(0d, CarnetEcartRules.constitutionGap(30d, 0d, 30d));
        assertEquals(0d, CarnetEcartRules.constitutionGap(30d, 30d, 0d));
    }
}
