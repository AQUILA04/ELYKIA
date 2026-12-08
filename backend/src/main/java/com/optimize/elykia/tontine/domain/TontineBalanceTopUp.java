package com.optimize.elykia.tontine.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Collecte faite à la livraison (complément encaissé à la remise) : elle augmente le solde disponible en entier,
 * sans ouvrir un mois ni reprendre une part société. Arithmétique exacte {@link BigDecimal}.
 */
public final class TontineBalanceTopUp {

    private TontineBalanceTopUp() {
    }

    public static boolean isTopUp(TontineCollection collection) {
        return collection != null
                && (Boolean.TRUE.equals(collection.getBalanceTopUp())
                || Boolean.TRUE.equals(collection.getIsDeliveryCollection()));
    }

    public static List<TontineCollection> regular(List<TontineCollection> collections) {
        if (collections == null || collections.isEmpty()) {
            return List.of();
        }
        List<TontineCollection> regular = new ArrayList<>();
        for (TontineCollection collection : collections) {
            if (!isTopUp(collection)) {
                regular.add(collection);
            }
        }
        return regular;
    }

    public static void apply(TontineMember member, List<TontineCollection> collections) {
        if (member == null || collections == null || collections.isEmpty()) {
            return;
        }
        BigDecimal extra = TontineMoney.ZERO;
        for (TontineCollection collection : collections) {
            if (!isTopUp(collection)) {
                continue;
            }
            extra = TontineMoney.add(extra, TontineMoney.of(collection.getAmount()));
            collection.setSocietyShareAmount(0.0);
        }
        if (!TontineMoney.isPositive(extra)) {
            return;
        }
        BigDecimal total = TontineMoney.of(member.getTotalContribution());
        BigDecimal available = TontineMoney.of(member.getAvailableContribution());
        member.setTotalContribution(TontineMoney.toDouble(TontineMoney.add(total, extra)));
        member.setAvailableContribution(TontineMoney.toDouble(TontineMoney.maxZero(TontineMoney.add(available, extra))));
    }
}
