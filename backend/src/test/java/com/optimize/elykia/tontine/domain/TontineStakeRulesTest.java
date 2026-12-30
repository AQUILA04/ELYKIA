package com.optimize.elykia.tontine.domain;

import com.optimize.common.entities.exception.CustomValidationException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TontineStakeRulesTest {

    @Test
    void hundredIsAccepted() {
        assertThatCode(() -> TontineStakeRules.requireMinimumDailyStake(new BigDecimal("100.00")))
                .doesNotThrowAnyException();
    }

    @Test
    void ninetyNineAndMissingStakeAreRefused() {
        assertThatThrownBy(() -> TontineStakeRules.requireMinimumDailyStake(new BigDecimal("99")))
                .isInstanceOf(CustomValidationException.class)
                .hasMessageContaining("100");
        assertThatThrownBy(() -> TontineStakeRules.requireMinimumDailyStake(null))
                .isInstanceOf(CustomValidationException.class);
    }
}
