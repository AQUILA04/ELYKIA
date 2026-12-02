package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;

public record CreditBalanceView(String commercialUsername, BigDecimal balance) {
}
