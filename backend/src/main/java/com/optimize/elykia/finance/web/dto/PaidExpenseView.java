package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PaidExpenseView(
        Long id,
        String typeName,
        BigDecimal amount,
        LocalDate expenseDate,
        String beneficiary,
        String description,
        String status,
        String paidFromKind,
        String receiptReference,
        Long remittanceId,
        boolean receiptStored,
        String budgetWarning,
        String documentNumber) {
}
