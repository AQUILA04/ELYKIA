package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;

public record ExpenseTypeView(
        Long id,
        String name,
        String code,
        String category,
        BigDecimal monthlyBudget,
        BigDecimal attachmentRequiredAbove,
        boolean countsAsAgencyCharge) {
}
