package com.optimize.elykia.tontine.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Part du reliquat d'une remise pack rendue en espèces (V2-K5, plan packs §5.5). Aucune espèce sous une mise
 * journalière de 200 : mises cumulées pour des packs commencés le même jour, sinon pack par pack.
 */
public final class TontinePackSurplusRule {

    public static final BigDecimal MIN_CASH_DAILY_STAKE = BigDecimal.valueOf(200);

    /** Un pack suivi : mise journalière de l'offre, début, prix et cotisations qui lui sont affectées. */
    public record Share(BigDecimal dailyStake, LocalDate startDate, BigDecimal price, BigDecimal collected) {
    }

    private TontinePackSurplusRule() {
    }

    public static BigDecimal cashAmount(BigDecimal available, BigDecimal orderTotal, List<Share> shares) {
        if (shares.isEmpty()) {
            return BigDecimal.ZERO;
        }
        BigDecimal prices = sum(shares.stream().map(Share::price).toList());
        BigDecimal surplus = available.subtract(orderTotal.max(prices)).max(BigDecimal.ZERO)
                .setScale(0, RoundingMode.DOWN);
        Map<LocalDate, List<Share>> groups = shares.stream().collect(Collectors.groupingBy(Share::startDate));
        if (groups.size() == 1) {
            return eligible(shares) ? surplus : BigDecimal.ZERO;
        }
        BigDecimal collected = sum(shares.stream().map(Share::collected).toList());
        if (collected.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal eligibleSurplus = BigDecimal.ZERO;
        for (List<Share> group : groups.values()) {
            if (!eligible(group)) {
                continue;
            }
            // Le net (part société déduite) est réparti au prorata des cotisations de chaque pack.
            BigDecimal balance = available.multiply(sum(group.stream().map(Share::collected).toList()))
                    .divide(collected, 2, RoundingMode.DOWN);
            eligibleSurplus = eligibleSurplus.add(
                    balance.subtract(sum(group.stream().map(Share::price).toList())).max(BigDecimal.ZERO));
        }
        return surplus.min(eligibleSurplus.setScale(0, RoundingMode.DOWN));
    }

    /** Vrai si la mise comparée d'au moins un groupe de packs atteint 200 par jour. */
    public static boolean anyCashEligible(List<Share> shares) {
        return shares.stream().collect(Collectors.groupingBy(Share::startDate)).values().stream()
                .anyMatch(TontinePackSurplusRule::eligible);
    }

    private static boolean eligible(List<Share> group) {
        return sum(group.stream().map(Share::dailyStake).toList()).compareTo(MIN_CASH_DAILY_STAKE) >= 0;
    }

    private static BigDecimal sum(List<BigDecimal> values) {
        return values.stream().filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
