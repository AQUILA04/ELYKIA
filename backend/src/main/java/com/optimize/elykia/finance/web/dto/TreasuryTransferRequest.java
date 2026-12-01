package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;

public record TreasuryTransferRequest(
        Long fromAccountId,
        Long toAccountId,
        BigDecimal amount,
        String nature,
        String reference,
        String note) {
}
