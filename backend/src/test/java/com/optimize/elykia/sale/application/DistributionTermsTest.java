package com.optimize.elykia.sale.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.sale.domain.Credit;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DistributionTermsTest {

    @Test
    void minimumStakeSettlesTheRemainingInThirtyDays() {
        assertEquals(100.0, DistributionTerms.minimumDailyStake(3_500.0, 500.0));
        assertEquals(34.0, DistributionTerms.minimumDailyStake(1_000.0, 0.0));
        assertEquals(0.0, DistributionTerms.minimumDailyStake(1_000.0, 1_000.0));
    }

    @Test
    void rejectsAStakeBelowTheThirtyDayMinimum() {
        Credit credit = new Credit();
        credit.setTotalAmount(9_000.0);
        credit.setAdvance(0.0);
        credit.setDailyStake(250.0);
        assertThrows(CustomValidationException.class, () -> DistributionTerms.assertConsistent(credit));
    }

    @Test
    void acceptsAHigherStake() {
        Credit credit = new Credit();
        credit.setTotalAmount(9_000.0);
        credit.setAdvance(0.0);
        credit.setDailyStake(500.0);
        assertDoesNotThrow(() -> DistributionTerms.assertConsistent(credit));
    }
}
