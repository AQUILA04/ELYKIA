package com.optimize.elykia.tontine.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Calcul pur de répartition prorata au franc entier du prix d'un pack sur ses lignes (RG-36 à RG-38, CH-10 A).
 * L'écart d'arrondi est reporté sur la ligne de plus forte valeur au détail afin de garantir exactement
 * {@code sum(allocatedLineAmount) == packPrice}.
 */
public final class TontinePackAllocator {

    private TontinePackAllocator() {
    }

    /**
     * Répartit {@code packPrice} (entier FCFA) au prorata de {@code retailLineAmounts}.
     * Retourne une liste de même taille dont la somme vaut strictement {@code packPrice} (échelle 2).
     */
    public static List<BigDecimal> allocateProrata(List<BigDecimal> retailLineAmounts, BigDecimal packPrice) {
        if (retailLineAmounts == null || retailLineAmounts.isEmpty()) {
            return List.of();
        }
        BigDecimal target = packPrice.setScale(0, RoundingMode.HALF_UP);
        BigDecimal totalRetail = retailLineAmounts.stream()
                .map(v -> v == null ? BigDecimal.ZERO : v)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<BigDecimal> result = new ArrayList<>(retailLineAmounts.size());
        if (totalRetail.compareTo(BigDecimal.ZERO) <= 0) {
            for (int i = 0; i < retailLineAmounts.size(); i++) {
                result.add(i == 0 ? target.setScale(2, RoundingMode.UNNECESSARY) : TontineMoney.ZERO);
            }
            return result;
        }

        int largestIdx = 0;
        BigDecimal largestRetail = BigDecimal.ZERO;
        BigDecimal allocatedSum = BigDecimal.ZERO;

        for (int i = 0; i < retailLineAmounts.size(); i++) {
            BigDecimal retail = retailLineAmounts.get(i) == null ? BigDecimal.ZERO : retailLineAmounts.get(i);
            if (retail.compareTo(largestRetail) > 0) {
                largestRetail = retail;
                largestIdx = i;
            }
            BigDecimal share = retail.multiply(target)
                    .divide(totalRetail, 0, RoundingMode.DOWN);
            result.add(share);
            allocatedSum = allocatedSum.add(share);
        }

        BigDecimal remainder = target.subtract(allocatedSum);
        if (remainder.compareTo(BigDecimal.ZERO) != 0) {
            result.set(largestIdx, result.get(largestIdx).add(remainder));
        }

        return result.stream()
                .map(v -> v.setScale(2, RoundingMode.HALF_UP))
                .toList();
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
