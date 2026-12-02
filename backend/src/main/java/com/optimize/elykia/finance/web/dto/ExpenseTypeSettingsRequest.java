package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;

public record ExpenseTypeSettingsRequest(
        String category,
        BigDecimal monthlyBudget,
        BigDecimal attachmentRequiredAbove,
        boolean countsAsAgencyCharge) {
}
