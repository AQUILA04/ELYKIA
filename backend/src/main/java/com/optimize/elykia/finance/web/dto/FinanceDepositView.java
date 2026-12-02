package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record FinanceDepositView(
        Long id,
        String receiptNumber,
        String authenticityCode,
        String commercialUsername,
        LocalDate businessDate,
        LocalDateTime receivedAt,
        String receivedBy,
        String status,
        BigDecimal amount,
        BigDecimal surplusAmount,
        String cancellationReason) {
}
