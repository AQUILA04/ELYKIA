package com.optimize.elykia.finance.application;

import com.optimize.elykia.finance.domain.FinanceDeposit;

/** Écritures de trésorerie déclenchées par un versement. */
public interface TreasuryPosting {

    void postDeposit(FinanceDeposit deposit);

    void reverseDeposit(FinanceDeposit deposit);
}
