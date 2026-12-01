package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;

public record DepositPaymentView(String mode, BigDecimal amount, String reference) {
}
