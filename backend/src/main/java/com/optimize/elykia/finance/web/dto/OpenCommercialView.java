package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;

public record OpenCommercialView(String commercialUsername, BigDecimal amountDue, BigDecimal amountDeposited, BigDecimal gapAmount) {
}
