package com.optimize.elykia.finance.domain;

import java.util.Set;

/** Coupures CFA acceptées au guichet. 500 existe en billet et en pièce. */
public final class DepositDenominations {

    public static final Set<Integer> BILLS = Set.of(10_000, 5_000, 2_000, 1_000, 500);
    public static final Set<Integer> COINS = Set.of(500, 250, 200, 100, 50, 25);

    private DepositDenominations() {
    }

    public static boolean allowed(int faceValue, DenominationKind kind) {
        if (kind == DenominationKind.BILL) {
            return BILLS.contains(faceValue);
        }
        if (kind == DenominationKind.COIN) {
            return COINS.contains(faceValue);
        }
        return false;
    }
}
