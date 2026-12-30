package com.optimize.elykia.inventory.api;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Répartition au franc entier du prix d'un pack sur ses lignes, au prorata de leur valeur de référence
 * (RG-69 à RG-71). L'écart d'arrondi va sur la ligne de plus forte valeur.
 */
public final class PackPriceAllocation {

    private PackPriceAllocation() {
    }

    public static List<BigDecimal> prorata(List<BigDecimal> referenceAmounts, BigDecimal packPrice) {
        if (referenceAmounts == null || referenceAmounts.isEmpty()) {
            return List.of();
        }
        BigDecimal target = packPrice.setScale(0, RoundingMode.HALF_UP);
        BigDecimal total = referenceAmounts.stream()
                .map(v -> v == null ? BigDecimal.ZERO : v)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<BigDecimal> result = new ArrayList<>(referenceAmounts.size());
        int largestIdx = 0;
        BigDecimal largest = BigDecimal.ZERO;
        BigDecimal allocated = BigDecimal.ZERO;
        for (int i = 0; i < referenceAmounts.size(); i++) {
            BigDecimal amount = referenceAmounts.get(i) == null ? BigDecimal.ZERO : referenceAmounts.get(i);
            if (amount.compareTo(largest) > 0) {
                largest = amount;
                largestIdx = i;
            }
            BigDecimal share = total.signum() > 0
                    ? amount.multiply(target).divide(total, 0, RoundingMode.DOWN)
                    : BigDecimal.ZERO;
            result.add(share);
            allocated = allocated.add(share);
        }
        result.set(largestIdx, result.get(largestIdx).add(target.subtract(allocated)));
        return result.stream()
                .map(v -> v.setScale(2, RoundingMode.HALF_UP))
                .toList();
    }
}
