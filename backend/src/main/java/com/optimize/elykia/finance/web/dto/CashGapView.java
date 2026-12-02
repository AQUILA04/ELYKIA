package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CashGapView(
        Long id,
        String commercialUsername,
        LocalDate businessDate,
        BigDecimal amount,
        BigDecimal coveredAmount,
        BigDecimal remaining,
        String status,
        String decision,
        LocalDate deferUntil,
        String debtReference,
        String note,
        boolean overdue) {
}
