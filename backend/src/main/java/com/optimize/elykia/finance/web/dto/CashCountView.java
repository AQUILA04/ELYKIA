package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CashCountView(
        Long id,
        Long accountId,
        LocalDate businessDate,
        BigDecimal calculatedAmount,
        BigDecimal countedAmount,
        BigDecimal gapAmount,
        String note,
        String countedBy) {
}
