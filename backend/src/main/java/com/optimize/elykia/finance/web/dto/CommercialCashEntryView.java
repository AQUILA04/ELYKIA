package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CommercialCashEntryView(
        String category,
        BigDecimal amount,
        String sourceType,
        String sourceId,
        LocalDate businessDate
) {
}
