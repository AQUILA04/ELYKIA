package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record OwnGapView(
        Long id,
        LocalDate businessDate,
        BigDecimal remaining,
        String status,
        LocalDate deferUntil,
        String note) {
}
