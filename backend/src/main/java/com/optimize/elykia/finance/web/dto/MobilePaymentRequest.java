package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;

public record MobilePaymentRequest(String mode, BigDecimal amount, String reference) {
}
