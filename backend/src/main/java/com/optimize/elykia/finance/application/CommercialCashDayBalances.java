package com.optimize.elykia.finance.application;

import com.optimize.elykia.finance.domain.CommercialCashDay;
import com.optimize.elykia.finance.domain.CommercialCashDayState;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Recalcule à verser, versé, écart et l'état qui en découle. Une journée soldée n'est pas rouverte ici. */
public final class CommercialCashDayBalances {

    private CommercialCashDayBalances() {
    }

    public static void apply(CommercialCashDay day, BigDecimal due, BigDecimal deposited) {
        BigDecimal owed = scale(due);
        BigDecimal paid = scale(deposited);
        BigDecimal gap = owed.subtract(paid);
        day.setAmountDue(owed);
        day.setAmountDeposited(paid);
        BigDecimal previousGap = scale(day.getGapAmount());
        day.setGapAmount(gap);
        if (day.getState() == CommercialCashDayState.SETTLED) {
            return;
        }
        if (day.getState() == CommercialCashDayState.DEFERRED) {
            if (gap.compareTo(previousGap) > 0) {
                day.setState(CommercialCashDayState.OPEN);
            } else if (gap.signum() == 0 && owed.signum() > 0) {
                // L'écart reporté vient d'être payé : la journée est versée.
                day.setState(CommercialCashDayState.DEPOSITED);
            }
            return;
        }
        if (gap.signum() == 0 && owed.signum() > 0) {
            day.setState(CommercialCashDayState.DEPOSITED);
            return;
        }
        if (gap.signum() > 0 && day.getState() == CommercialCashDayState.DEPOSITED) {
            day.setState(CommercialCashDayState.OPEN);
            return;
        }
        if (day.getState() == null) {
            day.setState(CommercialCashDayState.OPEN);
        }
    }

    public static BigDecimal scale(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
