package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;

public record DepositBillView(int faceValue, String kind, int quantity, BigDecimal amount) {
}
