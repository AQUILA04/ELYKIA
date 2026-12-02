package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;

public record RefundCreditBalanceRequest(String commercialUsername, BigDecimal amount, String reason, String note) {
}
