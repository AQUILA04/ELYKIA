package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;

public record TreasuryBalanceView(String kind, String label, BigDecimal balance, BigDecimal countGap) {
}
