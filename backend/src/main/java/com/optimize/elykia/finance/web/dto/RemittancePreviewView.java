package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record RemittancePreviewView(LocalDate periodStart, LocalDate periodEnd, BigDecimal calculatedAmount) {
}
