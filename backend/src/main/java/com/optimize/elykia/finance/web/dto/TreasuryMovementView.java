package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record TreasuryMovementView(
        Long id,
        LocalDate businessDate,
        Long fromAccountId,
        Long toAccountId,
        String fromLabel,
        String toLabel,
        BigDecimal amount,
        String nature,
        String reference,
        String note,
        String recordedBy,
        LocalDateTime recordedAt,
        boolean slipStored) {
}
