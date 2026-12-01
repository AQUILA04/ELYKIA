package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record SubmitRemittanceRequest(LocalDate periodStart, LocalDate periodEnd, BigDecimal countedAmount, String note) {
}
