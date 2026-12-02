package com.optimize.elykia.sale.application;

import com.optimize.elykia.finance.api.CashDebtPort;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;

@Service
public class CashDebtPortAdapter implements CashDebtPort {

    private final DebtService debts;

    public CashDebtPortAdapter(DebtService debts) {
        this.debts = debts;
    }

    @Override
    public String openShortage(String commercialUsername, LocalDate businessDate, BigDecimal amount, String note) {
        return debts.openShortageFromFinance(commercialUsername, businessDate, amount, note);
    }
}
