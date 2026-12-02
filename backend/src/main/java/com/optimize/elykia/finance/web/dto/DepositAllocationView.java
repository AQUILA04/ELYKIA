package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DepositAllocationView(LocalDate businessDate, String category, BigDecimal amount) {
}
