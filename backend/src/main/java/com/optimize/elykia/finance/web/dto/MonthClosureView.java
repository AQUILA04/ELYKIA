package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.util.List;

public record MonthClosureView(
        String month,
        String status,
        BigDecimal bankBalance,
        BigDecimal statementBalance,
        BigDecimal gapAmount,
        String gapNote,
        List<MonthCheckView> checks) {
}
