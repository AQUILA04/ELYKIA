package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CommercialCashDayView(
        String commercialUsername,
        LocalDate businessDate,
        String state,
        BigDecimal amountDue,
        BigDecimal amountDeposited,
        BigDecimal gapAmount,
        boolean signed
) {
}
