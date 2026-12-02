package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;

public record CommercialCashDaySummaryView(
        BigDecimal amountDue,
        BigDecimal amountDeposited,
        BigDecimal gapAmount,
        long unsettledDays,
        long settledDays
) {
}
