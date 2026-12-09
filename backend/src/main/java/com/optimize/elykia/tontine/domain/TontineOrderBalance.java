package com.optimize.elykia.tontine.domain;

import java.math.BigDecimal;

/**
 * Soldes affichés sur tout reçu ou détail de commande tontine (arithmétique exacte {@link BigDecimal}).
 */
public record TontineOrderBalance(double netContribution, double orderTotal, double amountDue,
                                  double refundableBalance, boolean delivered) {

    public static TontineOrderBalance of(BigDecimal netContribution, BigDecimal orderTotal, boolean delivered) {
        BigDecimal net = TontineMoney.maxZero(netContribution);
        BigDecimal total = TontineMoney.maxZero(orderTotal);
        BigDecimal gap = TontineMoney.subtract(total, net);
        BigDecimal due = gap.signum() > 0 ? gap : TontineMoney.ZERO;
        BigDecimal refund = gap.signum() < 0 ? gap.negate() : TontineMoney.ZERO;
        return new TontineOrderBalance(
                TontineMoney.toDouble(net),
                TontineMoney.toDouble(total),
                TontineMoney.toDouble(due),
                TontineMoney.toDouble(refund),
                delivered);
    }

    public static TontineOrderBalance of(double netContribution, double orderTotal, boolean delivered) {
        return of(TontineMoney.of(netContribution), TontineMoney.of(orderTotal), delivered);
    }

    public static TontineOrderBalance of(TontineDelivery delivery) {
        BigDecimal total = TontineMoney.of(delivery.getTotalAmount());
        TontineMember member = delivery.getTontineMember();
        boolean delivered = member != null && member.getDeliveryStatus() == TontineMemberDeliveryStatus.DELIVERED;
        if (delivered) {
            BigDecimal remaining = TontineMoney.maxZero(TontineMoney.of(delivery.getRemainingBalance()));
            return of(TontineMoney.add(total, remaining), total, true);
        }
        BigDecimal available = member != null ? TontineMoney.of(member.getAvailableContribution()) : TontineMoney.ZERO;
        return of(available, total, false);
    }

    public BigDecimal netContributionExact() {
        return TontineMoney.of(netContribution);
    }

    public BigDecimal orderTotalExact() {
        return TontineMoney.of(orderTotal);
    }

    public BigDecimal amountDueExact() {
        return TontineMoney.of(amountDue);
    }

    public BigDecimal refundableBalanceExact() {
        return TontineMoney.of(refundableBalance);
    }
}
