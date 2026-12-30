package com.optimize.elykia.tontine.domain;

import com.optimize.common.entities.exception.CustomValidationException;

import java.math.BigDecimal;

/**
 * Mise minimale d'une adhésion tontine, libre ou pack.
 * La mise d'un membre est toujours une mise par jour, quel que soit son rythme de versement.
 */
public final class TontineStakeRules {

    public static final int MIN_DAILY_STAKE = 100;

    private TontineStakeRules() {
    }

    public static void requireMinimumDailyStake(BigDecimal dailyStake) {
        if (dailyStake == null || dailyStake.compareTo(BigDecimal.valueOf(MIN_DAILY_STAKE)) < 0) {
            throw new CustomValidationException(
                    "La mise minimale est de " + MIN_DAILY_STAKE + " FCFA par jour.");
        }
    }
}
