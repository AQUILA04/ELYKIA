package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record OwnDepositView(
        Long id,
        String receiptNumber,
        String authenticityCode,
        LocalDate businessDate,
        BigDecimal amount,
        String status) {
}
