package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;

public record CashAccountClosureView(
        Long accountId,
        String kind,
        String label,
        BigDecimal calculatedAmount,
        BigDecimal countedAmount,
        BigDecimal gapAmount,
        boolean closed,
        boolean closedByAgency,
        String note) {
}
