package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record RemittancePreviewView(
        LocalDate periodStart,
        LocalDate periodEnd,
        BigDecimal calculatedAmount,
        BigDecimal expenseAmount,
        List<RemittanceExpenseView> expenses) {
}
