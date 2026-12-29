package com.optimize.elykia.tontine.domain;

import com.optimize.elykia.inventory.api.PackPriceAllocation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Calcul pur de répartition prorata au franc entier du prix d'un pack sur ses lignes (RG-36 à RG-38, CH-10 A).
 * L'écart d'arrondi est reporté sur la ligne de plus forte valeur au détail afin de garantir exactement
 * {@code sum(allocatedLineAmount) == packPrice}.
 */
public final class TontinePackAllocator {

    private TontinePackAllocator() {
    }

    /** Voir {@link PackPriceAllocation#prorata} : même règle pour toutes les opérations. */
    public static List<BigDecimal> allocateProrata(List<BigDecimal> retailLineAmounts, BigDecimal packPrice) {
        return PackPriceAllocation.prorata(retailLineAmounts, packPrice);
    }

    /** 31 jours × 10 mois de cotisation, moins un jour de part société par mois. */
    private static final BigDecimal NET_DAYS_PER_CYCLE = BigDecimal.valueOf(300);
    private static final BigDecimal STAKE_STEP = BigDecimal.valueOf(100);

    /**
     * Mise journalière proposée pour un pack (CH-03 A) : {@code ceil(packPrice / 300)} en francs entiers,
     * jamais sous {@code minDailyStake}, arrondie à la centaine supérieure.
     */
    public static BigDecimal computeAssociatedDailyStake(BigDecimal packPrice, BigDecimal minDailyStake) {
        BigDecimal floor = minDailyStake != null && minDailyStake.compareTo(BigDecimal.ZERO) > 0
                ? minDailyStake
                : BigDecimal.valueOf(200);
        BigDecimal raw = packPrice == null || packPrice.compareTo(BigDecimal.ZERO) <= 0
                ? BigDecimal.ZERO
                : packPrice.divide(NET_DAYS_PER_CYCLE, 0, RoundingMode.CEILING);
        return raw.max(floor)
                .divide(STAKE_STEP, 0, RoundingMode.CEILING)
                .multiply(STAKE_STEP)
                .setScale(2, RoundingMode.HALF_UP);
    }

    public static boolean isStakeStep(BigDecimal stake) {
        return stake != null && stake.remainder(STAKE_STEP).compareTo(BigDecimal.ZERO) == 0;
    }
}
