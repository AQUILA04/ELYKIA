package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PayExpenseRequest(
        Long expenseTypeId,
        BigDecimal amount,
        LocalDate expenseDate,
        String beneficiary,
        String description,
        String accountKind,
        String receiptReference) {
}
