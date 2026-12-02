package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;

public record RemittanceExpenseView(
        Long expenseId, String typeName, BigDecimal amount, String beneficiary, boolean receiptStored) {
}
