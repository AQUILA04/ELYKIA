package com.optimize.elykia.tontine.domain;

import java.math.BigDecimal;

/**
 * Part société saisie à la main (réajustement). Arithmétique exacte {@link BigDecimal}.
 */
public final class TontineSocietyShareOverride {

    private TontineSocietyShareOverride() {
    }

    public static void apply(TontineMember member) {
        if (member == null) {
            return;
        }
        BigDecimal computed = TontineMoney.of(member.getSocietyShare());
        member.setSocietyShareComputed(computed);
        BigDecimal overrideRaw = member.getSocietyShareOverride();
        if (overrideRaw == null) {
            return;
        }
        BigDecimal regularTotal = TontineMoney.of(member.getTotalContribution());
        if (!TontineMoney.isPositive(regularTotal)) {
            member.setSocietyShare(TontineMoney.ZERO);
            member.setAvailableContribution(TontineMoney.ZERO);
            return;
        }
        BigDecimal effective = TontineMoney.maxZero(TontineMoney.min(TontineMoney.of(overrideRaw), regularTotal));
        member.setSocietyShare(effective);
        member.setAvailableContribution(TontineMoney.maxZero(TontineMoney.subtract(regularTotal, effective)));
    }
}
